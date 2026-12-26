#!/usr/bin/env python3
"""CI が落ちた理由を、ログを読まずに分かる形で出す。

2 つの使い方がある。

  collect   CI の job の最後（`if: failure()`）で呼ぶ。落ちたコマンドのログ（run-logged.sh が残したもの）と
            テスト結果の XML から「何が・なぜ落ちたか」だけを取り出し、
              - $GITHUB_STEP_SUMMARY に Markdown で（人が Actions の画面で見る）
              - `::error` の注釈で（API の check-runs/<job id>/annotations から読める。agent が見る）
            出す。ログ全体は PASSED の行などで数千行になるので、そこから拾い直さなくてよくする。

  show      落ちた CI を直すときに、最初に呼ぶ。PR・run・ブランチの落ちた job を探し、collect が出した注釈を
            まとめて表示する。注釈が無い job（collect を入れていない workflow・checkout で落ちた job）は、
            落ちた step の名前とログの取り方だけを出す。

使い方（リポジトリの直下で）:
    python3 .github/scripts/ci_failure_summary.py show --pr 307
    python3 .github/scripts/ci_failure_summary.py show --run 51977129045
    python3 .github/scripts/ci_failure_summary.py show --branch main
    python3 .github/scripts/ci_failure_summary.py collect   # CI の中。手元で試すなら CI_LOG_DIR を指す
"""
from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field
from pathlib import Path
from typing import Callable

sys.dont_write_bytecode = True

DEFAULT_REPO = "TBSten/katachi"
# 注釈の題に付ける印。show がこれで collect の出したものを見分ける
MARK = "katachi-ci"
# GitHub は 1 step あたり error の注釈を 10 個までしか出さない。見出し 1 + 失敗 8 + 「ほか N 件」1
MAX_TEST_ANNOTATIONS = 8
MAX_TESTS_IN_SUMMARY = 30
STACK_LINES = 6
MESSAGE_CHARS = 600
ANNOTATION_CHARS = 2500
TAIL_LINES = 30
SKIP_DIRS = {".git", ".gradle", "node_modules", ".kotlin", ".idea"}

ANSI = re.compile(r"\x1b\[[0-9;]*[A-Za-z]")


# ---- 取り出す ----------------------------------------------------------------------------


@dataclass
class TestFailure:
    suite: str
    name: str
    kind: str  # failure / error
    message: str
    stack: list[str] = field(default_factory=list)

    @property
    def title(self) -> str:
        return f"{self.suite} > {self.name}"


@dataclass
class CommandFailure:
    command: str
    exit_code: int
    went_wrong: list[str]  # Gradle の「* What went wrong:」
    compile_errors: list[str]  # Kotlin の `e: file:///…`
    failed_tasks: list[str]  # `> Task :x:y FAILED`
    failed_tests: list[str]  # `Spec > name FAILED`
    tail: list[str]  # 上のどれも取れなかったときの末尾


def strip_ansi(text: str) -> str:
    return ANSI.sub("", text)


def short(text: str, limit: int) -> str:
    text = text.strip()
    return text if len(text) <= limit else text[: limit - 1] + "…"


def extract_command_failure(command: str, exit_code: int, log: str) -> CommandFailure:
    """Gradle・script の出力から、落ちた理由の行だけを拾う。"""
    lines = strip_ansi(log).splitlines()
    went_wrong: list[str] = []
    for i, line in enumerate(lines):
        if line.strip() == "* What went wrong:":
            for follow in lines[i + 1 :]:
                if follow.startswith("* Try:") or follow.startswith("* Exception is:"):
                    break
                if follow.strip():
                    went_wrong.append(follow.rstrip())
            break
    compile_errors = [l.strip() for l in lines if l.startswith("e: ") or re.match(r"^\S+\.(java|kt):\d+: error:", l)]
    failed_tasks = [l.strip() for l in lines if l.startswith("> Task ") and l.rstrip().endswith(" FAILED")]
    failed_tests = []
    for i, line in enumerate(lines):
        # `Spec > 名前 FAILED`（テストの行）。`> Task` は上で拾った
        if line.rstrip().endswith(" FAILED") and " > " in line and not line.startswith("> Task "):
            failed_tests.append(line.strip())
    found = went_wrong or compile_errors or failed_tasks or failed_tests
    tail = [] if found else [l.rstrip() for l in lines if l.strip()][-TAIL_LINES:]
    return CommandFailure(
        command=command,
        exit_code=exit_code,
        went_wrong=went_wrong[:15],
        compile_errors=compile_errors[:30],
        failed_tasks=failed_tasks[:10],
        failed_tests=failed_tests[:30],
        tail=tail,
    )


def parse_test_results(root: Path) -> list[TestFailure]:
    """`**/build/test-results/**/TEST-*.xml` の中の、失敗・エラーのテスト。"""
    failures: list[TestFailure] = []
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        if "build/test-results" not in Path(dirpath).as_posix():
            continue
        for filename in sorted(filenames):
            if not (filename.startswith("TEST-") and filename.endswith(".xml")):
                continue
            try:
                tree = ET.parse(Path(dirpath) / filename)
            except ET.ParseError:
                continue
            for case in tree.getroot().iter("testcase"):
                for kind in ("failure", "error"):
                    node = case.find(kind)
                    if node is None:
                        continue
                    suite = (case.get("classname") or tree.getroot().get("name") or "").rsplit(".", 1)[-1]
                    body = [l.rstrip() for l in (node.text or "").splitlines() if l.strip()]
                    failures.append(
                        TestFailure(
                            suite=suite,
                            name=case.get("name") or "?",
                            kind=kind,
                            message=short(node.get("message") or node.get("type") or "", MESSAGE_CHARS),
                            stack=body[:STACK_LINES],
                        )
                    )
    return failures


def read_logged_commands(log_dir: Path) -> list[tuple[str, int, str]]:
    """run-logged.sh が残した (コマンド, 終了コード, 出力) のうち、落ちたもの。"""
    found: list[tuple[str, int, str]] = []
    if not log_dir.is_dir():
        return found
    for exit_file in sorted(log_dir.glob("*.exit")):
        try:
            code = int(exit_file.read_text().strip())
        except ValueError:
            continue
        if code == 0:
            continue
        base = exit_file.with_suffix("")
        command_file = base.with_suffix(".cmd")
        command = command_file.read_text().strip() if command_file.exists() else base.name
        log_file = base.with_suffix(".log")
        log = log_file.read_text(errors="replace") if log_file.exists() else ""
        found.append((command, code, log))
    return found


# ---- 出す --------------------------------------------------------------------------------


def escape_data(text: str) -> str:
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def escape_property(text: str) -> str:
    return escape_data(text).replace(":", "%3A").replace(",", "%2C")


def error_command(title: str, message: str) -> str:
    """GitHub Actions の `::error` 注釈。message は改行を含んでよい。"""
    return f"::error title={escape_property(f'{MARK}: {title}')}::{escape_data(short(message, ANNOTATION_CHARS))}"


def command_text(failure: CommandFailure) -> str:
    parts: list[str] = [f"exit {failure.exit_code}"]
    if failure.went_wrong:
        parts += ["What went wrong:"] + failure.went_wrong
    if failure.compile_errors:
        parts += ["Kotlin のコンパイルエラー:"] + failure.compile_errors
    if failure.failed_tasks and not failure.went_wrong:
        parts += failure.failed_tasks
    if failure.failed_tests and not failure.went_wrong:
        parts += ["落ちたテスト:"] + failure.failed_tests
    if failure.tail:
        parts += ["出力の末尾:"] + failure.tail
    return "\n".join(parts)


def test_text(test: TestFailure) -> str:
    parts = [test.message] if test.message else []
    # JUnit の text の 1 行目は「型: message」で、message と重なることが多い
    parts += test.stack[1:] if test.stack and test.message and test.message in test.stack[0] else test.stack
    return "\n".join(parts)


def render_markdown(commands: list[CommandFailure], tests: list[TestFailure]) -> str:
    out = ["## CI が落ちた理由", ""]
    for c in commands:
        out += [f"### `{c.command}`", "", "```text", command_text(c), "```", ""]
    if tests:
        out += [f"### 落ちたテスト {len(tests)} 件", ""]
        for t in tests[:MAX_TESTS_IN_SUMMARY]:
            out += [f"<details><summary><code>{t.title}</code></summary>", "", "```text", test_text(t), "```", "", "</details>", ""]
        if len(tests) > MAX_TESTS_IN_SUMMARY:
            out += [f"ほか {len(tests) - MAX_TESTS_IN_SUMMARY} 件（`build/test-results` の XML を見る）", ""]
    if not commands and not tests:
        out += ["落ちたコマンドの記録もテストの失敗も見つからなかった（checkout・setup の段階で落ちたか、`run-logged.sh` を通していない step）。"
                " step のログを見る。", ""]
    return "\n".join(out)


def render_annotations(commands: list[CommandFailure], tests: list[TestFailure]) -> list[str]:
    out = [error_command("コマンドが落ちた", f"$ {short(c.command, 300)}\n{command_text(c)}") for c in commands[-1:]]
    for t in tests[:MAX_TEST_ANNOTATIONS]:
        out.append(error_command(f"テスト {t.title}", test_text(t)))
    if len(tests) > MAX_TEST_ANNOTATIONS:
        out.append(error_command("ほかのテスト", f"ほか {len(tests) - MAX_TEST_ANNOTATIONS} 件が落ちた。Actions のサマリーに全部ある"))
    return out


def collect(root: Path, log_dir: Path, summary_path: str | None, emit: Callable[[str], None]) -> int:
    commands = [extract_command_failure(c, code, log) for c, code, log in read_logged_commands(log_dir)]
    tests = parse_test_results(root)
    markdown = render_markdown(commands, tests)
    if summary_path:
        with open(summary_path, "a", encoding="utf-8") as f:
            f.write(markdown + "\n")
    else:
        emit(markdown)
    for line in render_annotations(commands, tests):
        emit(line)
    return 0


# ---- 見る（直す側） ----------------------------------------------------------------------


Gh = Callable[[str], object]


def gh_api(path: str) -> object:
    result = subprocess.run(["gh", "api", path], capture_output=True, text=True)
    if result.returncode != 0:
        raise SystemExit(f"gh api {path} が失敗した:\n{result.stderr.strip()}")
    return json.loads(result.stdout)


def guess_repo() -> str:
    env = os.environ.get("GITHUB_REPOSITORY")
    if env:
        return env
    remote = subprocess.run(["git", "remote", "get-url", "origin"], capture_output=True, text=True).stdout.strip()
    match = re.search(r"github\.com[:/]([^/]+/[^/.]+)", remote)
    return match.group(1) if match else DEFAULT_REPO


def failed_runs(repo: str, args: argparse.Namespace, gh: Gh) -> list[dict]:
    if args.run:
        return [gh(f"repos/{repo}/actions/runs/{args.run}")]  # type: ignore[list-item]
    if args.pr:
        sha = gh(f"repos/{repo}/pulls/{args.pr}")["head"]["sha"]  # type: ignore[index]
        query = f"head_sha={sha}"
    else:
        query = f"branch={args.branch}"
    runs = gh(f"repos/{repo}/actions/runs?{query}&per_page=100")["workflow_runs"]  # type: ignore[index]
    failing = ("failure", "timed_out")
    if args.all:
        return [r for r in runs if r.get("conclusion") in failing]
    # workflow ごとの最新の run だけ。そのあと直して再実行した古い失敗は見ない
    newest: dict[str, dict] = {}
    for run in runs:
        if run["name"] not in newest or run["created_at"] > newest[run["name"]]["created_at"]:
            newest[run["name"]] = run
    return [r for r in newest.values() if r.get("conclusion") in failing]


def show(args: argparse.Namespace, gh: Gh, out: Callable[[str], None]) -> int:
    repo = args.repo or guess_repo()
    runs = failed_runs(repo, args, gh)
    if not runs:
        out("落ちている run は無い（実行中・成功・取り消しだけ）。")
        return 0
    for run in runs:
        out(f"# {run['name']}  run {run['id']}  {run.get('html_url', '')}")
        jobs = gh(f"repos/{repo}/actions/runs/{run['id']}/jobs?per_page=100")["jobs"]  # type: ignore[index]
        for job in jobs:
            if job.get("conclusion") not in ("failure", "timed_out"):
                continue
            steps = [s["name"] for s in job.get("steps", []) if s.get("conclusion") == "failure"]
            out(f"\n## job {job['name']} (id {job['id']})  落ちた step: {', '.join(steps) or '?'}")
            notes = gh(f"repos/{repo}/check-runs/{job['id']}/annotations?per_page=100")
            ours = [n for n in notes if f"{MARK}:" in (n.get("title") or "")]  # type: ignore[union-attr]
            if ours:
                for n in ours:
                    out(f"\n### {n['title'].removeprefix(MARK + ': ')}\n{n['message']}")
            else:
                out(f"（{MARK} の注釈は無い）ログ: gh api repos/{repo}/actions/jobs/{job['id']}/logs | grep -nE 'FAILED|##\\[error\\]|e: |What went wrong' ")
    return 0


# ---- 入口 --------------------------------------------------------------------------------


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="cmd", required=True)
    c = sub.add_parser("collect", help="CI の中で、落ちた理由をサマリーと注釈に出す")
    c.add_argument("--root", default=".")
    c.add_argument("--log-dir", default=os.path.join(os.environ.get("RUNNER_TEMP", "/tmp"), "ci-logs"))
    s = sub.add_parser("show", help="落ちた CI の理由を、注釈からまとめて表示する")
    group = s.add_mutually_exclusive_group(required=True)
    group.add_argument("--pr", type=int)
    group.add_argument("--run", type=int)
    group.add_argument("--branch")
    s.add_argument("--repo")
    s.add_argument("--all", action="store_true", help="同じ workflow の古い失敗 run も出す")
    args = parser.parse_args(argv)
    if args.cmd == "collect":
        return collect(Path(args.root), Path(args.log_dir), os.environ.get("GITHUB_STEP_SUMMARY"), print)
    return show(args, gh_api, print)


if __name__ == "__main__":
    sys.exit(main())

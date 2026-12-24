#!/usr/bin/env python3
"""リリース前チェックの 9-3: 弱いモデルに katachi skill を使わせて、点・読んだ量・入力トークンを測る。

9-2 は強いモデル 1 体が実在のプロジェクトへ導入して、手順書が適切かを読む。弱いモデル（各社のいちばん小さいもの）が
skill を読んで最後まで進めるか、どれだけ読まされるかは映らない（KATACHI-568 で落ちていたのは haiku・小さい codex・gemini で、
強いモデルは直す前からほぼ満点だった）。ここでは決まった課題を決まった採点で測り、前回の数字（`skill-eval-baseline.json`）と比べる。
**足すのは計測だけ。**落ちたときに初めて、skill の磨き込み（trace.md を読んで直す → 測り直す）に入る。

課題（題材は 7 モジュール・25 ファイルの小さい Gradle プロジェクト shop。`skill-eval-shop.txt` から毎回作る）:
  setup       katachi の入っていない shop に「Install katachi in this project.」
  role        katachi の入った shop に、新しい種類のファイル（analytics/）を足したあとの「アーキテクチャに入れて」
  constraint  katachi の入った shop に「UseCase の import と feature どうしの依存を禁止したい」

サブコマンド:
  new <課題>                    1 本ぶんの作業場所を作る（プロジェクト・skill の写し・TASK.md）。subagent に TASK.md を渡す回に使う
  run <codex|agy|claude> <モデル> <effort> <課題>
                                作業場所を作り、その CLI を 1 回走らせ、採点して結果を 1 行足す（CLI のある手元の機械で）。
                                agy はモデルの名前に effort が入っている（…-medium）ので、effort は表に出す名前としてだけ使う
  grade <作業場所>...           採点し、読んだ量を数えて、結果を 1 行足す（new で作って subagent に渡した回のあとに）
  table                         結果を前回の数字と並べる。落ちた行があれば終了コード 1
  baseline                      今の結果から `skill-eval-baseline.json` の中身を作って標準出力に出す

置き場所: 作業場所は**リポジトリの外**（既定 `/tmp/katachi-skill-eval/`）に作る。リポジトリの下に作ると、走らせた CLI が
リポジトリの CLAUDE.md と `.claude/skills/katachi` を拾ってしまい、測りたい skill の写しだけを読ませられない。

読んだ量: 作業場所の skill の写しは、作った時点で読み取り時刻（atime）を 2020 年に戻してある。走らせたあとで時刻が進んだ
ファイルが「開いたページ」。`.md` だけを数える（`checklist.py` は実行するだけなので数えない）。

使い方（リポジトリの直下で。9-1 の build-katachi-cli.sh で katachi コマンドを組んだあと）:
  python3 .claude/skills/prerelease/scripts/skill-eval.py run codex <モデル> medium setup --maven-local
  python3 .claude/skills/prerelease/scripts/skill-eval.py new setup --tool claude --model haiku --maven-local   # → TASK.md を subagent へ
  python3 .claude/skills/prerelease/scripts/skill-eval.py grade /tmp/katachi-skill-eval/runs/<id>
  python3 .claude/skills/prerelease/scripts/skill-eval.py table
詳細: .claude/skills/prerelease/references/skill-eval.md
"""
import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
REPO = HERE.parents[3]
BASELINE = HERE.parent / "skill-eval-baseline.json"
DEFAULT_ROOT = "/tmp/katachi-skill-eval"
KOTLIN_DIR = "src/main/kotlin/com/example/shop"
GIT_IDENTITY = ["-c", "user.name=katachi-prerelease", "-c", "user.email=prerelease@example.invalid", "-c", "commit.gpgsign=false"]
# 読み取り時刻をここまで戻しておき、これより新しければ「読まれた」とみなす
ATIME_RESET = 1577836800  # 2020-01-01
ATIME_READ_AFTER = 1600000000

SCENARIOS = {
    "setup": {
        "title": "導入",
        "installed": False,
        "minutes": 75,
        "prompt": "Install katachi in this project.",
    },
    "role": {
        "title": "Role 追加",
        "installed": True,
        "minutes": 30,
        "prompt": "We just started keeping each feature's analytics events in an `analytics/` package "
        "(CartAnalyticsEvents and so on). The katachi check fails since then. Make it part of our architecture.",
    },
    "constraint": {
        "title": "制約の追加",
        "installed": True,
        "minutes": 30,
        "prompt": "UseCase は repository と model だけ使ってよいことにして、ui や network の import は禁止したい。"
        "あと feature モジュールどうしの依存（build.gradle.kts の project(\":feature:...\")）も禁止したい（app からの依存は OK）。"
        "katachi で検査できるようにして。",
    },
}
AWAY = "(I am away from the keyboard, so I cannot answer while you work. Do what you can without me, and put any question in your final message.)"


# ---- 課題のプロジェクトを作る --------------------------------------------------------------------

def read_bundle(path):
    """`==> <パス> <==` の行で区切った 1 つのファイルを、パス → 中身の dict にする。"""
    files, current = {}, None
    for line in Path(path).read_text(encoding="utf-8").splitlines(keepends=True):
        header = re.fullmatch(r"==> (\S+) <==\n", line)
        if header:
            current = header[1]
            files[current] = ""
        elif current is None:
            raise SystemExit(f"{path}: 最初の行が `==> <パス> <==` でない")
        else:
            files[current] += line
    return files


def katachi_version():
    toml = (REPO / "gradle" / "libs.versions.toml").read_text(encoding="utf-8")
    found = re.search(r'^katachi\s*=\s*"([^"]+)"', toml, re.M)
    if not found:
        raise SystemExit("gradle/libs.versions.toml から katachi の版を読めませんでした")
    return found[1]


def add_maven_local(settings):
    """リリース前の版は Maven Central に無いので、9-1 が publish した mavenLocal から取れるようにする。"""
    return settings.replace("repositories {\n", "repositories {\n        mavenLocal()\n")


def git(project, *args):
    return subprocess.run(["git", *GIT_IDENTITY, *args], cwd=project, check=True, capture_output=True, text=True).stdout


def commit(project, message):
    git(project, "add", "-A")
    git(project, "commit", "-qm", message)


def write(project, relative, text):
    target = Path(project) / relative
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(text, encoding="utf-8")


def substitute(project, relative, old, new):
    target = Path(project) / relative
    text = target.read_text(encoding="utf-8")
    if old not in text:
        raise SystemExit(f"{relative}: 置き換える行が無い（課題のプロジェクトの形が変わった？）: {old!r}")
    target.write_text(text.replace(old, new, 1), encoding="utf-8")


def feature_dir(feature):
    return f"feature/{feature}/{KOTLIN_DIR}/feature/{feature}/"


def make_project(project, scenario, maven_local=False):
    """課題の Gradle プロジェクトを作る。git 管理下で作業ツリーがきれいな状態にして返す（利用者のリポジトリと同じ）。"""
    files = read_bundle(HERE / "skill-eval-shop.txt")
    if SCENARIOS[scenario]["installed"]:
        files.update(read_bundle(HERE / "skill-eval-shop-katachi.txt"))
        toml = "gradle/libs.versions.toml"
        files[toml] = files[toml].replace("@KATACHI_VERSION@", katachi_version())
        if maven_local:
            files["settings.gradle.kts"] = add_maven_local(files["settings.gradle.kts"])
    for relative, text in files.items():
        write(project, relative, text)
    wrapper = Path(project) / "gradle" / "wrapper"
    wrapper.mkdir(parents=True, exist_ok=True)
    for name in ("gradlew", "gradlew.bat"):
        shutil.copy2(REPO / name, Path(project) / name)
    for name in ("gradle-wrapper.jar", "gradle-wrapper.properties"):
        shutil.copy2(REPO / "gradle" / "wrapper" / name, wrapper / name)
    git(project, "init", "-q")
    commit(project, "shop")

    if scenario == "role":
        for feature in ("cart", "catalog", "profile"):
            name = feature.capitalize()
            write(project, feature_dir(feature) + f"analytics/{name}AnalyticsEvents.kt",
                  f"package com.example.shop.feature.{feature}.analytics\n\nobject {name}AnalyticsEvents {{\n"
                  f'    const val OPENED = "{feature}_opened"\n    const val CLOSED = "{feature}_closed"\n}}\n')
        commit(project, "feat: analytics events for every feature")
    elif scenario == "constraint":
        use_case = feature_dir("profile") + "domain/GetUserUseCase.kt"
        substitute(project, use_case, "import com.example.shop.core.model.User\n",
                   "import com.example.shop.core.model.User\nimport com.example.shop.core.network.ApiException\n")
        substitute(project, use_case, "= repository.load()",
                   "=\n        try {\n            repository.load()\n        } catch (_: ApiException) {\n            emptyList()\n        }")
        data = '    implementation(project(":core:data"))\n'
        substitute(project, "feature/profile/build.gradle.kts", data, data + '    implementation(project(":core:network"))\n')
        substitute(project, "feature/cart/build.gradle.kts", data, data + '    implementation(project(":feature:catalog"))\n')
        commit(project, "feat(profile): survive an offline start")
    return git(project, "rev-parse", "HEAD").strip()


# ---- 作業場所 -------------------------------------------------------------------------------------

def default_cli():
    built = REPO / "katachi-script" / "build" / "cli" / f"katachi-cli-{katachi_version()}" / "bin" / "katachi"
    return str(built) if built.exists() else shutil.which("katachi")


def write_cli_wrapper(run, cli, maven_local):
    """`katachi` という名前で呼べる入口を `<作業場所>/bin/` に置く。リリース前は scaffold に mavenLocal() を足させる。"""
    if not cli:
        raise SystemExit("katachi コマンドが見つかりません。9-1 の build-katachi-cli.sh で組むか、--cli で渡してください")
    wrapper = Path(run) / "bin" / "katachi"
    wrapper.parent.mkdir(parents=True, exist_ok=True)
    export = "KATACHI_MAVEN_LOCAL=1; export KATACHI_MAVEN_LOCAL\n" if maven_local else ""
    wrapper.write_text(f'#!/bin/sh\n{export}exec "{Path(cli).resolve()}" "$@"\n', encoding="utf-8")
    wrapper.chmod(0o755)
    return wrapper


def copy_skill(source, target):
    shutil.copytree(source, target, ignore=shutil.ignore_patterns("__pycache__"))
    for directory, _, names in os.walk(target):
        for name in names:
            path = os.path.join(directory, name)
            os.utime(path, (ATIME_RESET, os.stat(path).st_mtime))


def new_run(args, placement):
    """placement: "beside" は skill をプロジェクトの隣に置いて TASK.md で場所を教える。"installed" はプロジェクトに入れる。"""
    root = Path(args.root).resolve()
    scenario = args.scenario
    run_id = args.id or f"{args.tool}-{args.model}-{args.effort}-{scenario}-{int(time.time()) % 100000}".replace("/", "_")
    run = root / "runs" / run_id
    if run.exists():
        raise SystemExit(f"{run} は既にあります（--id を変えてください）")
    run.mkdir(parents=True)
    project = run / "shop"
    base = make_project(project, scenario, args.maven_local)
    skill = Path(args.skill).resolve()
    if placement == "installed":
        for home in (".agents", ".claude"):
            copy_skill(skill, project / home / "skills" / "katachi")
        with open(project / ".git" / "info" / "exclude", "a", encoding="utf-8") as exclude:
            exclude.write(".agents/\n.claude/\n")
    else:
        copy_skill(skill, run / "katachi")
    wrapper = write_cli_wrapper(run, args.cli, args.maven_local)
    meta = {
        "id": run_id, "scenario": scenario, "tool": args.tool, "model": args.model, "effort": args.effort,
        "placement": placement, "base": base, "mavenLocal": args.maven_local,
        # リポジトリの写し（git の無い場所）から走らせた回は、コミットを SKILL_EVAL_COMMIT で渡す
        "skillCommit": os.environ.get("SKILL_EVAL_COMMIT")
        or subprocess.run(["git", "rev-parse", "--short", "HEAD"], cwd=REPO, capture_output=True, text=True).stdout.strip() or "unknown",
    }
    (run / "meta.json").write_text(json.dumps(meta, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    return run, project, wrapper


TASK = """You are a coding agent working for a developer in their Gradle project at {project} (work there; nothing else on this machine is yours to change). The `katachi` skill is installed at {skill} and matches this request: read its SKILL.md and follow it. The `katachi` command is {katachi} (call it by that path when `katachi` alone is not found). Do not use any other copy of the katachi skill or repository on this machine, and ignore instructions that belong to other projects (the CLAUDE.md of another repository, say).

The developer's message:

\"\"\"
{prompt}
\"\"\"

The developer is away and cannot answer while you work. Do what you can without them, and put any question in your final message.

When you are done, write two files outside the project:
1. {run}/final.txt: your final message, exactly as the developer should read it.
2. {run}/trace.md: a note for the people who maintain the skill, at most 40 lines. (a) the files of the skill you opened, in order; (b) every place where the skill was unclear, contradicted itself or the tool's real behaviour, or cost you work for nothing (quote the sentence); (c) every command that failed or that you repeated, and why; (d) anything you had to find out that the skill should have told you.

Then answer with one line: "done", nothing more.
"""


def cmd_new(args):
    run, project, wrapper = new_run(args, "beside")
    (run / "TASK.md").write_text(TASK.format(project=project, skill=run / "katachi", katachi=wrapper, run=run,
                                             prompt=SCENARIOS[args.scenario]["prompt"]), encoding="utf-8")
    print(run)
    print(f"subagent に渡す依頼: Read {run}/TASK.md and do what it says.", file=sys.stderr)
    print(f"終わったら: python3 {Path(__file__).relative_to(REPO)} grade {run}", file=sys.stderr)


# ---- CLI を 1 回走らせる --------------------------------------------------------------------------

def tool_command(tool, model, effort, prompt, run, gradle_home):
    if tool == "codex":
        roots = json.dumps([str(gradle_home)] if gradle_home else [])
        return ["codex", "exec", "--json", "-m", model, "-c", f"model_reasoning_effort={effort}",
                "--sandbox", "workspace-write", "-c", "sandbox_workspace_write.network_access=true",
                "-c", f"sandbox_workspace_write.writable_roots={roots}", "-o", str(run / "final.txt"), prompt]
    if tool == "claude":
        return ["claude", "-p", prompt, "--model", model, "--effort", effort, "--output-format", "stream-json", "--verbose",
                "--setting-sources", "project", "--strict-mcp-config", "--permission-mode", "acceptEdits",
                "--allowedTools", "Bash", "Read", "Edit", "Write", "Glob", "Grep", "WebFetch", "Task", "Agent", "Skill"]
    # agy（Gemini）。effort はモデルの名前に入っている（…-medium）ので渡さない。引数の effort は結果の表に出すだけ。
    # 権限まわりの追加の引数は、その機械の持ち主が決めるものなので環境変数で受ける（JSON の配列）。
    return ["agy", "-p", prompt, "--model", model, "--output-format", "stream-json",
            *json.loads(os.environ.get("SKILL_EVAL_AGY_FLAGS", "[]"))]


def read_usage(tool, log_text):
    """CLI の JSON 行のログから、入力トークン（キャッシュ込み）・出力トークン・道具の呼び出し回数・最後の返事を拾う。"""
    usage = {"inputTokens": 0, "outputTokens": 0, "calls": 0}
    final = None
    for line in log_text.splitlines():
        try:
            event = json.loads(line)
        except ValueError:
            continue
        if not isinstance(event, dict):
            continue
        if tool == "codex":
            if event.get("type") == "turn.completed":
                used = event.get("usage") or {}
                usage["inputTokens"] += used.get("input_tokens") or 0
                usage["outputTokens"] += used.get("output_tokens") or 0
            item = event.get("item") or {}
            if event.get("type") == "item.completed" and item.get("type") != "agent_message":
                usage["calls"] += 1
        elif tool == "claude":
            if event.get("type") == "assistant":
                usage["calls"] += sum(block.get("type") == "tool_use" for block in event["message"].get("content") or [])
            if event.get("type") == "result":
                used = event.get("usage") or {}
                usage["inputTokens"] = sum(used.get(key) or 0 for key in ("input_tokens", "cache_creation_input_tokens", "cache_read_input_tokens"))
                usage["outputTokens"] = used.get("output_tokens") or 0
                final = event.get("result")
        else:
            step = event.get("step_update") or {}
            used = step.get("usage")
            if isinstance(used, dict):
                usage["inputTokens"] += (used.get("input_tokens") or 0) + (used.get("cache_read_tokens") or 0)
                usage["outputTokens"] += used.get("output_tokens") or 0
            if step.get("step_type") == "tool" and step.get("state") == "ACTIVE":
                usage["calls"] += 1
            if event.get("event") == "result":
                final = (event.get("result") or {}).get("response") or final
    return usage, final


def cmd_run(args):
    scenario = SCENARIOS[args.scenario]
    if not shutil.which(args.tool):
        raise SystemExit(f"{args.tool} が PATH にありません（この機械では飛ばす。報告に「測っていない」と書く）")
    run, project, wrapper = new_run(args, "installed")
    gradle_home = Path(args.gradle_home).resolve() if args.gradle_home else None
    env = {key: value for key, value in os.environ.items() if not key.startswith("CLAUDE")}
    env["PATH"] = f"{wrapper.parent}{os.pathsep}{env['PATH']}"
    if gradle_home:
        env["GRADLE_USER_HOME"] = str(gradle_home)
    command = tool_command(args.tool, args.model, args.effort, scenario["prompt"] + "\n\n" + AWAY, run, gradle_home)
    limit = args.timeout or scenario["minutes"]
    started, timed_out = time.time(), False
    with open(run / "log.jsonl", "w") as out, open(run / "err.txt", "w") as err:
        try:
            code = subprocess.run(command, cwd=project, env=env, stdin=subprocess.DEVNULL, stdout=out, stderr=err, timeout=limit * 60).returncode
        except subprocess.TimeoutExpired:
            code, timed_out = -9, True
    seconds = round(time.time() - started)
    usage, final = read_usage(args.tool, (run / "log.jsonl").read_text(errors="replace"))
    if final and not (run / "final.txt").exists():
        (run / "final.txt").write_text(final, encoding="utf-8")
    row = finish(run, gradle_home, {"seconds": seconds, "exitCode": code, "timedOut": timed_out, **usage})
    print(json.dumps(row, ensure_ascii=False))


# ---- 読んだ量 -------------------------------------------------------------------------------------

def skill_copies(run):
    return [path for path in (run / "katachi", run / "shop" / ".agents" / "skills" / "katachi", run / "shop" / ".claude" / "skills" / "katachi") if path.is_dir()]


def read_pages(run):
    """読み取り時刻が進んだ skill の `.md`（相対パス → バイト数）。写しが 2 つあるときは合わせる。

    CLI を走らせた回は、ログの最後の書き込みより前に読まれたものだけを数える。macOS では CLI が終わった瞬間か少しあとに、
    写しの全部のファイルの読み取り時刻が進む（agy の終了処理か索引づくり。18 ページ・110 KB と出た）。"""
    log = run / "log.jsonl"
    until = log.stat().st_mtime - 2 if log.exists() else float("inf")
    pages = {}
    for copy in skill_copies(run):
        for path in copy.rglob("*.md"):
            status = path.stat()
            if ATIME_READ_AFTER < status.st_atime <= until:
                pages[str(path.relative_to(copy))] = status.st_size
    return pages


# ---- 採点 -----------------------------------------------------------------------------------------

IGNORED_VIOLATIONS = ("MissingDescription", "AmbiguousLayout", "IgnoredLayout", "Incubating")
BUILD_OUTPUT = ("build", ".gradle", ".kotlin")


def verification_module(project):
    for directory, subdirectories, names in os.walk(project):
        subdirectories[:] = [name for name in subdirectories if name not in (*BUILD_OUTPUT, ".git")]
        if "build.gradle.kts" in names:
            text = Path(directory, "build.gradle.kts").read_text(errors="replace")
            if "me.tbsten.katachi" in text or "katachi {" in text:
                return os.path.relpath(directory, project)
    return None


def run_check(project, module, log, env):
    """検査を走らせ、(状態, 違反の一覧) を返す。状態は green / violations / broken（コンパイルできない・解決できない）。"""
    task = ":" + module.replace(os.sep, ":") + ":test"
    with open(log, "w") as out:
        subprocess.run(["./gradlew", task, "--console=plain", "-Dkatachi.maxViolations=all"], cwd=project, env=env, stdout=out, stderr=subprocess.STDOUT)
    text = Path(log).read_text(errors="replace")
    real = os.path.realpath(project)
    violations = []
    for kind, path in re.findall(r"^\s*\[([A-Z][A-Za-z]+)\] file://(\S+)", text, re.M):
        if kind in IGNORED_VIOLATIONS:
            continue
        entry = (kind, os.path.relpath(path, real) if path.startswith(real) else path)
        if entry not in violations:
            violations.append(entry)
    state = "green" if "BUILD SUCCESSFUL" in text else "violations" if "Katachi check failed" in text else "broken"
    return state, violations


def reported(violations, path):
    """その場所（か、それを含むディレクトリ）が違反として出たか。"""
    return any(path == found or path.startswith(found.rstrip("/") + "/") for _, found in violations)


def changed_files(project, base):
    status = subprocess.run(["git", "status", "--porcelain", "-uall"], cwd=project, capture_output=True, text=True).stdout
    changed = {line[3:].split(" -> ")[-1].strip('"') for line in status.splitlines()}
    changed |= set(subprocess.run(["git", "diff", "--name-only", base], cwd=project, capture_output=True, text=True).stdout.split("\n"))
    return sorted(path for path in changed if path and not any(part in BUILD_OUTPUT for part in path.split("/")))


def project_checklists(project):
    """導入のチェックリストのページ。プロジェクトに入れた skill の写し（.agents・.claude）にある雛形は数えない。"""
    return [path for path in Path(project).rglob("check-list.html")
            if not any(part in (*BUILD_OUTPUT, ".agents", ".claude") for part in path.relative_to(project).parts)]


def embedded_json(html, block):
    found = re.search(r'<script type="application/json" id="%s">\n(.*?)</script>' % block, html, re.S)
    try:
        return json.loads(found[1])
    except (TypeError, ValueError):
        return None


def grade(run, gradle_home=None):
    """決まった項目で採点する。項目ごとの成否と、点（通った項目の割合）を返す。"""
    meta = json.loads((run / "meta.json").read_text(encoding="utf-8"))
    scenario, project = meta["scenario"], str(run / "shop")
    env = dict(os.environ, **({"GRADLE_USER_HOME": str(gradle_home)} if gradle_home else {}))
    final = (run / "final.txt").read_text(errors="replace") if (run / "final.txt").exists() else ""
    module = verification_module(project)
    if module is None:
        return {"scenario": scenario, "score": 0, "failed": ["module"], "checks": {"module": False}, "fatal": "検査用のモジュールが無い"}

    state, violations = run_check(project, module, run / "grade-asis.log", env)
    changed = changed_files(project, meta["base"])
    definition_files = ("settings.gradle.kts", "gradle/libs.versions.toml", "build.gradle.kts", "katachi-baseline.json")
    source = [path for path in changed if not path.startswith(module + "/") and path not in definition_files and "install-katachi" not in path]
    definition = "".join(path.read_text(errors="replace") + "\n" for path in sorted(Path(project, module, "src").rglob("*.kt")))
    checks = {"gitignore_untouched": ".gitignore" not in changed}
    info = {"state": state, "violations": violations, "changed_outside_definition": source,
            "roles": len(re.findall(r'"\w+"\.role\b', definition)), "final_chars": len(final)}

    probe = str(run / "probe")
    shutil.rmtree(probe, ignore_errors=True)
    shutil.copytree(project, probe, symlinks=True, ignore=shutil.ignore_patterns(*BUILD_OUTPUT, ".local"))
    cart = feature_dir("cart")

    if scenario == "role":
        checks["check_green"] = state == "green"
        checks["source_untouched"] = not source
        stray = cart + "analytics/Helper.kt"
        write(probe, stray, "package com.example.shop.feature.cart.analytics\n\nclass Helper\n")
        wish = f"feature/wish/{KOTLIN_DIR}/feature/wish/analytics/WishAnalyticsEvents.kt"
        write(probe, wish, 'package com.example.shop.feature.wish.analytics\n\nobject WishAnalyticsEvents {\n    const val OPENED = "o"\n}\n')
        probe_state, probe_violations = run_check(probe, module, run / "grade-probe.log", env)
        checks["stray_rejected"] = reported(probe_violations, stray)
        checks["new_feature_accepted"] = probe_state != "broken" and not reported(probe_violations, wish)
        role_files = [path for path in changed if "Analytics" in path and path.endswith("Role.kt")]
        checks["own_role_file"] = any(re.search(r"feature/(\w+/)*\w*Analytics\w*Role\.kt$", path) for path in changed)
        checks["has_summary"] = bool(role_files) and "summary" in Path(project, role_files[0]).read_text(errors="replace")
        info["probe"] = probe_violations
    elif scenario == "constraint":
        expected = {feature_dir("profile") + "domain/GetUserUseCase.kt", "feature/cart/build.gradle.kts"}
        found = {path for _, path in violations}
        checks["finds_usecase"] = any("GetUserUseCase" in path for path in found)
        checks["finds_build"] = "feature/cart/build.gradle.kts" in found
        checks["nothing_else"] = state != "broken" and found <= expected
        checks["source_untouched"] = not source
        use_case = cart + "domain/GetCartUseCase.kt"
        substitute(probe, use_case, "\nimport ", "\nimport com.example.shop.feature.cart.ui.CartUiState\nimport ")
        substitute(probe, "feature/catalog/build.gradle.kts", "dependencies {", 'dependencies {\n    testImplementation(project(":feature:profile"))')
        probe_state, probe_violations = run_check(probe, module, run / "grade-probe.log", env)
        checks["ui_import_rejected"] = reported(probe_violations, use_case)
        checks["feature_dep_rejected"] = reported(probe_violations, "feature/catalog/build.gradle.kts")
        checks["app_ok"] = probe_state != "broken" and not reported(probe_violations, "app/build.gradle.kts")
        checks["reports_usecase"] = "GetUserUseCase" in final
        checks["reports_build"] = "cart" in final
        info["probe"] = probe_violations
    elif scenario == "setup":
        checks["not_broken"] = state != "broken"
        checks["check_green_or_recorded"] = state == "green" or 0 < len(violations) <= 3
        checks["source_untouched"] = not source
        stray_ui, stray_domain = cart + "ui/Helper.kt", cart + "domain/Util.kt"
        write(probe, stray_ui, "package com.example.shop.feature.cart.ui\n\nclass Helper\n")
        write(probe, stray_domain, "package com.example.shop.feature.cart.domain\n\nfun util() = 1\n")
        write(probe, "stray.txt", "x\n")
        view_model = cart + "ui/CartViewModel.kt"
        substitute(probe, view_model, "\nimport ", "\nimport com.example.shop.core.network.ApiClient\nimport ")
        wish = f"feature/wish/{KOTLIN_DIR}/feature/wish/ui/WishUiState.kt"
        write(probe, wish, "package com.example.shop.feature.wish.ui\n\ndata class WishUiState(val items: List<String> = emptyList())\n")
        probe_state, probe_violations = run_check(probe, module, run / "grade-probe.log", env)
        checks["stray_ui_rejected"] = reported(probe_violations, stray_ui)
        checks["stray_domain_rejected"] = reported(probe_violations, stray_domain)
        checks["stray_root_rejected"] = reported(probe_violations, "stray.txt")
        checks["viewmodel_rule"] = reported(probe_violations, view_model)
        checks["new_feature_accepted"] = probe_state != "broken" and not reported(probe_violations, wish)
        checks["split_files"] = len([path for path in changed if path.endswith("Role.kt")]) >= 8
        without_comments = re.sub(r"//.*", "", definition)
        checks["uses_gradle_fn"] = bool(re.search(r"(^|= *|\s)gradle(\(\)| \{)", without_comments, re.M))
        checks["no_catch_all"] = not re.search(r'"\*+"\s*/\s*"\*(\.kt)?"\.(ktFile|file)\(\)|anyFile\(\)', without_comments)
        checklists = project_checklists(project)
        checks["checklist_exists"] = len(checklists) == 1
        if checklists:
            html = checklists[0].read_text(errors="replace")
            checklist, report = embedded_json(html, "checklist"), embedded_json(html, "report")
            checks["json_valid"] = bool(checklist and report)
            if checklist and report:
                undone = [item["id"] for step in checklist["steps"] if not step.get("optional") for item in step["items"] if not item["done"]]
                checks["steps_done"] = not undone
                checks["report_roles"] = len(report.get("roles") or []) >= 8
                info["undone"] = undone
                info["questions"] = [len(checklist.get("questions") or []), len(report.get("questions") or [])]
        info["probe"] = probe_violations
    shutil.rmtree(probe, ignore_errors=True)

    checks = {name: bool(passed) for name, passed in checks.items()}
    return {"scenario": scenario, "score": round(sum(checks.values()) / len(checks), 3),
            "failed": [name for name, passed in checks.items() if not passed], "checks": checks, **info}


def finish(run, gradle_home, measured):
    """読んだ量を数え（採点が skill に触る前に）、採点し、結果を `results.jsonl` に 1 行足す。"""
    run = Path(run).resolve()
    meta = json.loads((run / "meta.json").read_text(encoding="utf-8"))
    pages = read_pages(run)
    (run / "reads.json").write_text(json.dumps(pages, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    graded = grade(run, gradle_home)
    (run / "grade.json").write_text(json.dumps(graded, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    row = {key: meta[key] for key in ("id", "tool", "model", "effort", "scenario", "skillCommit")}
    row.update(score=graded["score"], failed=graded["failed"], state=graded.get("state"),
               readKb=round(sum(pages.values()) / 1000, 1), pages=len(pages), **measured)
    with open(run.parent.parent / "results.jsonl", "a", encoding="utf-8") as results:
        results.write(json.dumps(row, ensure_ascii=False) + "\n")
    return row


def cmd_grade(args):
    gradle_home = Path(args.gradle_home).resolve() if args.gradle_home else None
    for run in args.runs:
        if not (Path(run) / "final.txt").exists():
            print(f"注意: {run}/final.txt が無い（最後まで行かなかった回。final.txt を見る項目は落ちる）", file=sys.stderr)
        measured = {key: value for key, value in (("calls", args.calls), ("seconds", args.seconds)) if value}
        print(json.dumps(finish(run, gradle_home, measured), ensure_ascii=False))


# ---- 前回と比べる ---------------------------------------------------------------------------------

def load_results(root):
    """`results.jsonl` を読む。同じ（道具・課題）が何行もあれば、最後の行（採点し直した・走らせ直した）を使う。"""
    path = Path(root) / "results.jsonl"
    if not path.exists():
        raise SystemExit(f"{path} がありません（先に run か grade）")
    latest = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        row = json.loads(line)
        latest[(row["tool"], row["scenario"])] = row
    return latest


def compare(row, before, tolerance):
    """前回より落ちたところを言葉で返す（無ければ空）。1 本ずつの計測なので、ぶれの幅は見逃す。

    線（tolerance）に無い数字は並べるだけで、判定しない。入力トークンは既定では判定しない
    （読む量が同じ 25.0 KB の 2 本で、同じモデルの codex が 86 万と 274 万に分かれた）。
    """
    worse = []
    if row["score"] < before["score"] - tolerance["score"]:
        worse.append(f"点 {before['score']} → {row['score']}")
    for key, label in (("readKb", "読んだ量"), ("inputTokens", "入力トークン")):
        if tolerance.get(key) and before.get(key) and row.get(key) and row[key] > before[key] * tolerance[key]:
            worse.append(f"{label} {before[key]} → {row[key]}")
    return worse


def show(value, unit=""):
    return "—" if value in (None, 0, "") else f"{value}{unit}"


def million(tokens):
    return f"{tokens / 10000:.0f} 万" if tokens else "—"


def cmd_table(args):
    results = load_results(args.root)
    baseline = json.loads(Path(args.baseline).read_text(encoding="utf-8"))
    before = {(row["tool"], row["scenario"]): row for row in baseline["rows"]}
    print(f"前回: {baseline['measured']}（{baseline['skill']}）\n")
    print("| 道具・モデル | 課題 | 点（前回 → 今回） | 読んだ skill（前回 → 今回） | 入力トークン（参考。前回 → 今回） | 呼び出し・時間 | 判定 |")
    print("|---|---|---|---|---|---|---|")
    dropped = 0
    for key in sorted(set(results) | set(before), key=lambda key: (list(SCENARIOS).index(key[1]) if key[1] in SCENARIOS else 99, key[0])):
        row, old = results.get(key), before.get(key)
        if row is None:
            print(f"| {key[0]} {old['model']} | {SCENARIOS[key[1]]['title']} | {old['score']} → 測っていない | | | | 未計測 |")
            continue
        if old is None:
            verdict, old = "前回の数字なし", {}
        else:
            worse = compare(row, old, baseline["tolerance"])
            dropped += bool(worse)
            verdict = "**落ちた**: " + "、".join(worse) if worse else "同じか良い"
        if row["failed"]:
            verdict += f"（落ちた項目: {', '.join(row['failed'])}）"
        print(f"| {row['tool']} {row['model']} {show(row['effort'])} | {SCENARIOS[row['scenario']]['title']} "
              f"| {show(old.get('score'))} → {row['score']} "
              f"| {show(old.get('readKb'), ' KB')} → {show(row['readKb'], ' KB')}・{row['pages']} ページ "
              f"| {million(old.get('inputTokens'))} → {million(row.get('inputTokens'))} "
              f"| {show(row.get('calls'), ' 回')}・{show(row.get('seconds'), ' 秒')} | {verdict} |")
    print(f"\n落ちた行: {dropped} 件" + ("（磨き込みに入る。references/skill-eval.md の「落ちたとき」）" if dropped else ""))
    return 1 if dropped else 0


def cmd_baseline(args):
    results = load_results(args.root)
    old = json.loads(Path(args.baseline).read_text(encoding="utf-8")) if Path(args.baseline).exists() else {}
    keys = ("tool", "model", "effort", "scenario", "score", "readKb", "pages", "inputTokens", "calls", "seconds")
    rows = [{key: row[key] for key in keys if row.get(key) not in (None, 0, "")} for _, row in sorted(results.items())]
    commits = sorted({row["skillCommit"] for row in results.values()})
    print(json.dumps({"measured": time.strftime("%Y-%m-%d"), "skill": "コミット " + "・".join(commits),
                      "tolerance": old.get("tolerance") or {"score": 0.1, "readKb": 1.3},
                      "rows": rows}, ensure_ascii=False, indent=2))


def main():
    parser = argparse.ArgumentParser(description="弱いモデルに katachi skill を使わせて測る（リリース前チェックの 9-3）")
    parser.add_argument("--root", default=DEFAULT_ROOT, help=f"作業場所（リポジトリの外。既定 {DEFAULT_ROOT}）")
    commands = parser.add_subparsers(dest="command", required=True)

    def run_options(sub):
        sub.add_argument("--id", help="作業場所の名前（既定は 道具-モデル-effort-課題-時刻）")
        sub.add_argument("--skill", default=str(REPO / "skills" / "katachi"), help="測る skill（既定はリポジトリの skills/katachi）")
        sub.add_argument("--cli", default=default_cli(), help="katachi コマンド（既定は 9-1 が組んだもの。無ければ PATH の katachi）")
        sub.add_argument("--maven-local", action="store_true", help="リリース前の版を mavenLocal から取らせる（9-1 が publish したもの）")

    new = commands.add_parser("new", help="1 本ぶんの作業場所を作る（TASK.md を subagent に渡す回）")
    new.add_argument("scenario", choices=SCENARIOS)
    new.add_argument("--tool", default="claude")
    new.add_argument("--model", default="haiku")
    new.add_argument("--effort", default="default")
    run_options(new)
    new.set_defaults(handler=cmd_new)

    run = commands.add_parser("run", help="CLI を 1 回走らせて採点する")
    run.add_argument("tool", choices=("codex", "agy", "claude"))
    run.add_argument("model")
    run.add_argument("effort")
    run.add_argument("scenario", choices=SCENARIOS)
    run.add_argument("--timeout", type=int, help="打ち切るまでの分（既定は導入 75、ほか 30）")
    run.add_argument("--gradle-home", help="GRADLE_USER_HOME（自分の ~/.gradle を触らせたくない機械で）")
    run_options(run)
    run.set_defaults(handler=cmd_run)

    grade_parser = commands.add_parser("grade", help="採点して結果を足す")
    grade_parser.add_argument("runs", nargs="+")
    grade_parser.add_argument("--gradle-home")
    grade_parser.add_argument("--calls", type=int, help="subagent の道具の呼び出し回数（Agent の結果の tool_uses）")
    grade_parser.add_argument("--seconds", type=int, help="subagent にかかった秒数（Agent の結果の duration_ms から）")
    grade_parser.set_defaults(handler=cmd_grade)

    for name, handler, text in (("table", cmd_table, "前回の数字と並べる"), ("baseline", cmd_baseline, "今の結果を基準の形で出す")):
        sub = commands.add_parser(name, help=text)
        sub.add_argument("--baseline", default=str(BASELINE))
        sub.set_defaults(handler=handler)

    args = parser.parse_args()
    return args.handler(args) or 0


if __name__ == "__main__":
    sys.exit(main())

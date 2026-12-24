#!/usr/bin/env python3
"""skill-eval.py のテスト（モデルも Gradle も動かさない。題材を作る所・読んだ量・ログの読み取り・前回との比較）。
リポジトリの直下で: python3 -m unittest discover -s .claude/skills/prerelease/scripts -p 'test_skill_eval.py'"""
import contextlib
import importlib.util
import io
import json
import os
import subprocess
import sys
import tempfile
import time
import unittest
from pathlib import Path

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


E = load("skill_eval", HERE / "skill-eval.py")


def git(project, *args):
    return subprocess.run(["git", *args], cwd=project, capture_output=True, text=True, check=True).stdout


class ProjectTest(unittest.TestCase):
    def test_the_two_bundles_hold_whole_files(self):
        shop = E.read_bundle(HERE / "skill-eval-shop.txt")
        katachi = E.read_bundle(HERE / "skill-eval-shop-katachi.txt")
        self.assertEqual(len([path for path in shop if path.endswith(".kt")]), 25)
        self.assertIn("settings.gradle.kts", shop)
        self.assertTrue(all(text.endswith("\n") for text in {**shop, **katachi}.values()))
        # katachi を入れた形は、入れる前の形に重ねるもの: 検査用モジュールと、書き換わる 2 ファイルだけ
        outside = sorted(path for path in katachi if not path.startswith("architecture-test/"))
        self.assertEqual(outside, ["gradle/libs.versions.toml", "settings.gradle.kts"])
        self.assertIn('katachi = "@KATACHI_VERSION@"', katachi["gradle/libs.versions.toml"])

    def test_setup_starts_from_a_clean_repository_without_katachi(self):
        with tempfile.TemporaryDirectory() as directory:
            project = Path(directory) / "shop"
            base = E.make_project(project, "setup")
            self.assertEqual(git(project, "status", "--porcelain"), "")
            self.assertEqual(git(project, "rev-parse", "HEAD").strip(), base)
            self.assertFalse((project / "architecture-test").exists())
            self.assertTrue(os.access(project / "gradlew", os.X_OK))
            self.assertTrue((project / "gradle" / "wrapper" / "gradle-wrapper.jar").exists())

    def test_role_and_constraint_start_from_katachi_and_one_more_commit(self):
        with tempfile.TemporaryDirectory() as directory:
            role = Path(directory) / "role"
            E.make_project(role, "role")
            self.assertEqual(len(git(role, "log", "--oneline").splitlines()), 2)
            self.assertIn(f'katachi = "{E.katachi_version()}"', (role / "gradle" / "libs.versions.toml").read_text())
            self.assertEqual(len(list(role.glob("feature/*/src/main/kotlin/com/example/shop/feature/*/analytics/*AnalyticsEvents.kt"))), 3)
            self.assertEqual(E.verification_module(str(role)), "architecture-test")

            constraint = Path(directory) / "constraint"
            E.make_project(constraint, "constraint", maven_local=True)
            self.assertIn('project(":feature:catalog")', (constraint / "feature" / "cart" / "build.gradle.kts").read_text())
            self.assertIn("ApiException", (constraint / E.feature_dir("profile") / "domain" / "GetUserUseCase.kt").read_text())
            # リリース前の版は mavenLocal から: プラグインと依存の両方の解決先に足す
            self.assertEqual((constraint / "settings.gradle.kts").read_text().count("mavenLocal()"), 2)

    def test_changed_files_leave_out_what_a_build_writes(self):
        with tempfile.TemporaryDirectory() as directory:
            project = Path(directory) / "shop"
            base = E.make_project(project, "setup")
            (project / ".gitignore").write_text("")  # 除外設定の無いプロジェクトでも、ビルドの出力は変更に数えない
            E.write(project, ".kotlin/errors/errors-1.log", "x\n")
            E.write(project, "app/build/classes/A.class", "x\n")
            E.write(project, "app/New.kt", "class New\n")
            self.assertEqual(E.changed_files(str(project), base), [".gitignore", "app/New.kt"])


class ReadPagesTest(unittest.TestCase):
    def test_only_markdown_that_was_opened_after_the_copy_counts(self):
        with tempfile.TemporaryDirectory() as directory:
            source = Path(directory) / "skill"
            E.write(source, "SKILL.md", "a" * 1000)
            E.write(source, "references/setup/small-project.md", "b" * 2000)
            E.write(source, "references/setup/README.md", "c" * 3000)
            E.write(source, "scripts/checklist.py", "d" * 4000)
            run = Path(directory) / "run"
            E.copy_skill(source, run / "katachi")
            self.assertEqual(E.read_pages(run), {})
            for opened in ("SKILL.md", "references/setup/small-project.md", "scripts/checklist.py"):
                os.utime(run / "katachi" / opened, (time.time(), time.time()))
            self.assertEqual(E.read_pages(run), {"SKILL.md": 1000, "references/setup/small-project.md": 2000})

    def test_a_skill_installed_twice_in_the_project_counts_once(self):
        with tempfile.TemporaryDirectory() as directory:
            source = Path(directory) / "skill"
            E.write(source, "SKILL.md", "a" * 1000)
            run = Path(directory) / "run"
            for home in (".agents", ".claude"):
                E.copy_skill(source, run / "shop" / home / "skills" / "katachi")
                os.utime(run / "shop" / home / "skills" / "katachi" / "SKILL.md", (time.time(), time.time()))
            self.assertEqual(E.read_pages(run), {"SKILL.md": 1000})


    def test_what_is_touched_when_the_cli_ends_does_not_count(self):
        with tempfile.TemporaryDirectory() as directory:
            source = Path(directory) / "skill"
            E.write(source, "SKILL.md", "a" * 1000)
            E.write(source, "references/setup/README.md", "c" * 3000)
            run = Path(directory) / "run"
            E.copy_skill(source, run / "katachi")
            now = time.time()
            E.write(run, "log.jsonl", "{}\n")
            os.utime(run / "log.jsonl", (now, now))
            os.utime(run / "katachi" / "SKILL.md", (now - 60, now - 60))  # 作業の途中で読んだ
            os.utime(run / "katachi" / "references" / "setup" / "README.md", (now, now))  # CLI が終わる瞬間に進んだ
            self.assertEqual(E.read_pages(run), {"SKILL.md": 1000})


class GradeTest(unittest.TestCase):
    def test_the_template_inside_an_installed_skill_is_not_the_checklist_of_the_project(self):
        # grade は Gradle を走らせるので、ここでは一覧の作り方だけを確かめる（同じ式を grade が使う）
        with tempfile.TemporaryDirectory() as directory:
            project = Path(directory) / "shop"
            E.write(project, ".local/install-katachi/check-list.html", "x")
            for home in (".agents", ".claude"):
                for language in ("ja", "en"):
                    E.write(project, f"{home}/skills/katachi/assets/{language}/check-list.html", "x")
            E.write(project, "app/build/check-list.html", "x")
            found = E.project_checklists(str(project))
            self.assertEqual([str(path.relative_to(project)) for path in found], [".local/install-katachi/check-list.html"])


class UsageTest(unittest.TestCase):
    def test_agy_adds_the_cache_and_counts_the_tool_steps(self):
        log = "\n".join(json.dumps(event) for event in (
            {"step_update": {"step_type": "tool", "state": "ACTIVE"}},
            {"step_update": {"step_type": "tool", "state": "DONE"}},
            {"step_update": {"step_type": "agent_response", "usage": {"input_tokens": 100, "cache_read_tokens": 900, "output_tokens": 30, "thinking_tokens": 5, "total_tokens": 1035}}},
            {"step_update": {"step_type": "tool", "state": "ACTIVE"}},
            {"step_update": {"step_type": "agent_response", "usage": {"input_tokens": 200, "cache_read_tokens": 1800, "output_tokens": 20}}},
            {"event": "result", "result": {"response": "installed"}},
        ))
        usage, final = E.read_usage("agy", log)
        self.assertEqual(usage, {"inputTokens": 3000, "outputTokens": 50, "calls": 2})
        self.assertEqual(final, "installed")

    def test_codex_adds_up_the_turns(self):
        log = "\n".join(json.dumps(event) for event in (
            {"type": "item.completed", "item": {"type": "command_execution"}},
            {"type": "item.completed", "item": {"type": "agent_message"}},
            {"type": "turn.completed", "usage": {"input_tokens": 1000, "cached_input_tokens": 800, "output_tokens": 50}},
            {"type": "item.completed", "item": {"type": "file_change"}},
            {"type": "turn.completed", "usage": {"input_tokens": 2000, "cached_input_tokens": 1500, "output_tokens": 70}},
        )) + "\nnot json\n"
        usage, final = E.read_usage("codex", log)
        self.assertEqual(usage, {"inputTokens": 3000, "outputTokens": 120, "calls": 2})
        self.assertIsNone(final)

    def test_claude_counts_the_cache_as_input(self):
        log = "\n".join(json.dumps(event) for event in (
            {"type": "assistant", "message": {"content": [{"type": "tool_use"}, {"type": "text"}, {"type": "tool_use"}]}},
            {"type": "result", "result": "done", "usage": {"input_tokens": 10, "cache_creation_input_tokens": 200, "cache_read_input_tokens": 3000, "output_tokens": 40}},
        ))
        usage, final = E.read_usage("claude", log)
        self.assertEqual(usage, {"inputTokens": 3210, "outputTokens": 40, "calls": 2})
        self.assertEqual(final, "done")


class TableTest(unittest.TestCase):
    TOLERANCE = {"score": 0.1, "readKb": 1.3, "inputTokens": 1.5}

    def test_what_stays_inside_the_noise_is_not_worse(self):
        before = {"score": 1.0, "readKb": 25.0, "inputTokens": 1000000}
        self.assertEqual(E.compare({"score": 0.938, "readKb": 30.2, "inputTokens": 1400000}, before, self.TOLERANCE), [])
        self.assertEqual(E.compare({"score": 1.0, "readKb": 30.2}, before, self.TOLERANCE), [])  # トークンを測っていない回

    def test_each_number_is_named_when_it_drops(self):
        before = {"score": 1.0, "readKb": 25.0, "inputTokens": 1000000}
        worse = E.compare({"score": 0.875, "readKb": 64.6, "inputTokens": 1600000}, before, self.TOLERANCE)
        self.assertEqual(len(worse), 3)
        self.assertIn("点 1.0 → 0.875", worse)

    def test_a_number_without_a_line_is_shown_but_not_judged(self):
        before = {"score": 1.0, "readKb": 25.0, "inputTokens": 864907}
        row = {"score": 1.0, "readKb": 25.0, "inputTokens": 2742701}  # 同じ skill の codex の 2 本
        self.assertEqual(E.compare(row, before, {"score": 0.1, "readKb": 1.3}), [])

    def table(self, rows, baseline_rows):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "results.jsonl").write_text("".join(json.dumps(row) + "\n" for row in rows), encoding="utf-8")
            baseline = root / "baseline.json"
            baseline.write_text(json.dumps({"measured": "2026-12-24", "skill": "x", "tolerance": self.TOLERANCE, "rows": baseline_rows}), encoding="utf-8")
            out = io.StringIO()
            with contextlib.redirect_stdout(out):
                code = E.cmd_table(type("Args", (), {"root": str(root), "baseline": str(baseline)}))
            return code, out.getvalue()

    def row(self, **changes):
        return {"id": "r", "tool": "claude", "model": "haiku", "effort": "default", "scenario": "setup", "skillCommit": "abc",
                "score": 1.0, "failed": [], "readKb": 25.0, "pages": 2, **changes}

    def test_the_last_line_of_a_pair_is_the_one_compared(self):
        code, text = self.table([self.row(score=0.5, failed=["not_broken"]), self.row()], [self.row()])
        self.assertEqual(code, 0)
        self.assertIn("同じか良い", text)

    def test_a_drop_ends_with_exit_code_1_and_what_was_not_measured_is_said(self):
        code, text = self.table([self.row(readKb=64.6, pages=8)], [self.row(), self.row(tool="codex", model="small")])
        self.assertEqual(code, 1)
        self.assertIn("**落ちた**: 読んだ量 25.0 → 64.6", text)
        self.assertIn("測っていない", text)


if __name__ == "__main__":
    unittest.main()

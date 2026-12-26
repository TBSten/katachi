#!/usr/bin/env python3
"""ci_failure_summary.py のテスト。リポジトリの直下で: python3 -m unittest discover -s .github/scripts -p 'test_*.py'"""
import argparse
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ci_failure_summary as S  # noqa: E402

GRADLE_TEST_FAILURE = """\
> Task :katachi:test FROM-CACHE

ProjectArchitectureSpec > 全体が宣言どおり FAILED
    me.tbsten.katachi.check.KatachiArchitectureAssertionError at ProjectArchitectureSpec.kt:21

32 tests completed, 1 failed

> Task :architecture-test:test FAILED

FAILURE: Build failed with an exception.

* What went wrong:
Execution failed for task ':architecture-test:test'.
> There were failing tests. See the report at: file:///x/index.html

* Try:
> Run with --scan to get full insights.

* Exception is:
org.gradle.api.tasks.TaskExecutionException: Execution failed
\tat org.gradle.api.internal.tasks.execution.ExecuteActionsTaskExecuter.lambda
"""

XML = """\
<testsuite name="me.tbsten.katachi.FooSpec">
  <testcase classname="me.tbsten.katachi.FooSpec" name="a &gt; ok"/>
  <testcase classname="me.tbsten.katachi.FooSpec" name="a &gt; ng">
    <failure message="expected:&lt;1&gt; but was:&lt;2&gt;" type="AssertionError">AssertionError: expected:&lt;1&gt; but was:&lt;2&gt;
\tat Foo.kt:1
\tat Bar.kt:2</failure>
  </testcase>
  <testcase classname="me.tbsten.katachi.FooSpec" name="boom"><error message="null" type="NullPointerException">NPE
\tat Baz.kt:3</error></testcase>
</testsuite>
"""


class ExtractCommandFailure(unittest.TestCase):
    def test_gradle_takes_what_went_wrong_and_drops_the_stack_and_passed_lines(self):
        f = S.extract_command_failure("./gradlew check", 1, GRADLE_TEST_FAILURE)
        self.assertEqual(
            f.went_wrong,
            [
                "Execution failed for task ':architecture-test:test'.",
                "> There were failing tests. See the report at: file:///x/index.html",
            ],
        )
        self.assertEqual(f.failed_tasks, ["> Task :architecture-test:test FAILED"])
        self.assertEqual(f.failed_tests, ["ProjectArchitectureSpec > 全体が宣言どおり FAILED"])
        self.assertEqual(f.tail, [])
        self.assertNotIn("TaskExecutionException", S.command_text(f))

    def test_kotlin_compile_errors(self):
        log = "> Task :katachi:compileKotlin FAILED\ne: file:///a/B.kt:3:4 Unresolved reference: x\nw: warning\n"
        f = S.extract_command_failure("./gradlew build", 1, log)
        self.assertEqual(f.compile_errors, ["e: file:///a/B.kt:3:4 Unresolved reference: x"])

    def test_ansi_colors_are_dropped(self):
        f = S.extract_command_failure("c", 1, "\x1b[31m* What went wrong:\x1b[0m\n".replace("\x1b[31m", "").replace("\x1b[0m", "") + "x\n")
        self.assertEqual(f.went_wrong, ["x"])
        self.assertEqual(S.strip_ansi("\x1b[31mred\x1b[0m"), "red")

    def test_plain_script_falls_back_to_the_tail(self):
        log = "\n".join(f"line {i}" for i in range(100))
        f = S.extract_command_failure("python3 x.py", 2, log)
        self.assertEqual(len(f.tail), S.TAIL_LINES)
        self.assertEqual(f.tail[-1], "line 99")


class ParseTestResults(unittest.TestCase):
    def test_failures_and_errors_only_and_xml_outside_test_results_is_ignored(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            d = root / "mod" / "build" / "test-results" / "test"
            d.mkdir(parents=True)
            (d / "TEST-a.xml").write_text(XML)
            (d / "binary.bin").write_text("x")
            other = root / "mod" / "src"
            other.mkdir(parents=True)
            (other / "TEST-b.xml").write_text(XML)
            (d / "TEST-broken.xml").write_text("<testsuite>")
            tests = S.parse_test_results(root)
        self.assertEqual([t.title for t in tests], ["FooSpec > a > ng", "FooSpec > boom"])
        self.assertEqual([t.kind for t in tests], ["failure", "error"])
        self.assertEqual(S.test_text(tests[0]), "expected:<1> but was:<2>\n\tat Foo.kt:1\n\tat Bar.kt:2")


class Render(unittest.TestCase):
    def test_workflow_command_escapes(self):
        line = S.error_command("a: b, c", "x%y\nz")
        self.assertEqual(line, "::error title=katachi-ci%3A a%3A b%2C c::x%25y%0Az")

    def test_annotations_stay_within_github_limit(self):
        tests = [S.TestFailure("S", f"t{i}", "failure", "m") for i in range(50)]
        cmd = S.extract_command_failure("c", 1, "* What went wrong:\nx\n")
        lines = S.render_annotations([cmd], tests)
        self.assertLessEqual(len(lines), 10)
        self.assertIn("ほか 42 件", lines[-1])

    def test_markdown_without_anything_says_where_to_look(self):
        self.assertIn("step のログを見る", S.render_markdown([], []))

    def test_markdown_has_command_and_tests(self):
        cmd = S.extract_command_failure("./gradlew check", 1, GRADLE_TEST_FAILURE)
        md = S.render_markdown([cmd], [S.TestFailure("FooSpec", "ng", "failure", "boom")])
        self.assertIn("### `./gradlew check`", md)
        self.assertIn("FooSpec > ng", md)


class Collect(unittest.TestCase):
    def test_reads_only_the_commands_that_failed_and_writes_summary_and_annotations(self):
        with tempfile.TemporaryDirectory() as tmp:
            logs = Path(tmp) / "ci-logs"
            env = {**os.environ, "CI_LOG_DIR": str(logs)}
            script = Path(__file__).resolve().parent / "run-logged.sh"
            ok = subprocess.run([str(script), "bash", "-c", "echo fine"], env=env, capture_output=True, text=True)
            self.assertEqual((ok.returncode, ok.stdout), (0, "fine\n"))
            bad = subprocess.run([str(script), "bash", "-c", "echo '* What went wrong:'; echo oops; exit 7"], env=env, capture_output=True, text=True)
            self.assertEqual(bad.returncode, 7)
            self.assertIn("oops", bad.stdout)

            summary = Path(tmp) / "summary.md"
            emitted: list[str] = []
            S.collect(Path(tmp) / "empty", logs, str(summary), emitted.append)
            text = summary.read_text()
        self.assertIn("exit 7", text)
        self.assertIn("oops", text)
        self.assertEqual(len(emitted), 1)
        self.assertNotIn("fine", emitted[0])


class Show(unittest.TestCase):
    def gh(self, path):
        data = {
            "repos/o/r/pulls/5": {"head": {"sha": "abc"}},
            "repos/o/r/actions/runs?head_sha=abc&per_page=100": {
                "workflow_runs": [
                    {"id": 1, "name": "CI", "conclusion": "failure", "created_at": "2026-01-01T00:00:00Z"},
                    {"id": 2, "name": "CI", "conclusion": "success", "created_at": "2026-01-01T01:00:00Z"},
                    {"id": 3, "name": "Docs", "conclusion": "failure", "created_at": "2026-01-01T00:00:00Z"},
                    {"id": 4, "name": "Labels", "conclusion": "success", "created_at": "2026-01-01T00:00:00Z"},
                ]
            },
            "repos/o/r/actions/runs/3/jobs?per_page=100": {
                "jobs": [
                    {"id": 30, "name": "docs", "conclusion": "failure", "steps": [{"name": "Build", "conclusion": "failure"}]},
                    {"id": 31, "name": "other", "conclusion": "success", "steps": []},
                ]
            },
            "repos/o/r/check-runs/30/annotations?per_page=100": [
                {"title": "katachi-ci: コマンドが落ちた", "message": "$ npm run build\nexit 1"},
                {"title": "", "message": "Process completed with exit code 1."},
            ],
        }
        return data[path]

    def test_shows_only_the_newest_failing_run_per_workflow_and_our_annotations(self):
        args = argparse.Namespace(pr=5, run=None, branch=None, repo="o/r", all=False)
        out: list[str] = []
        S.show(args, self.gh, out.append)
        text = "\n".join(out)
        self.assertIn("# Docs  run 3", text)
        self.assertIn("落ちた step: Build", text)
        self.assertIn("$ npm run build", text)
        self.assertNotIn("run 1", text)  # CI は再実行で成功した
        self.assertNotIn("Process completed", text)

    def test_no_failure(self):
        gh = lambda path: {"workflow_runs": [{"id": 1, "name": "CI", "conclusion": "success", "created_at": "x"}]}
        out: list[str] = []
        S.show(argparse.Namespace(pr=None, run=None, branch="main", repo="o/r", all=False), gh, out.append)
        self.assertIn("落ちている run は無い", out[0])


if __name__ == "__main__":
    unittest.main()

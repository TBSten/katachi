"""workflow.py（prerelease の骨組み）のテスト。

python3 -m unittest discover -s .claude/skills/prerelease/scripts -p 'test_workflow.py'
手順の一覧は本物（lint）と、テスト用の小さな一覧（動き）の両方で確かめる。標準ライブラリだけ。
"""
import contextlib
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parent))
import workflow as wf  # noqa: E402
from workflow_steps import Cmd, STEPS, Step  # noqa: E402

PY = "{py}"


def step(id_, kind="script", **kw):
    return Step(id_, f"手順 {id_}", kind, **kw)


def ok_cmd(code=0, out=None, stdout_to=None, **kw):
    prog = "import sys\n" + (f"print({out!r})\n" if out else "") + f"sys.exit({code})"
    return Cmd((PY, "-c", prog), stdout_to=stdout_to, **kw)


CHECKLIST = """# リリース前チェックリスト

## 1. 前提チェック

- [ ] 今回のリリースバージョン: 1.2.3

## 2. 翻訳

- [ ] 訳した: {TODO}
- [ ] 残り: {TODO}

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 9. インストール

- [ ] 9-1 通った: {TODO}
- [ ] 9-2 導入できた: {TODO}
- [ ] 過去の判断どおりで出さなかった: 3 件

## そのほか

- なし
"""


class Env:
    """テスト用の作業場所と Ctx。"""

    def __init__(self, steps, where="cloud", checklist=CHECKLIST):
        self._tmp = tempfile.TemporaryDirectory()
        self.root = Path(self._tmp.name)
        self.rd = self.root / "rd"
        self.rd.mkdir()
        (self.rd / "prerelease-check-list.md").write_text(checklist, encoding="utf-8")
        self.ctx = wf.Ctx(self.root, self.rd, steps, where=where)
        self.ctx.save({"steps": {}, "version": "1.2.3"})

    def state(self):
        return self.ctx.load()

    def status(self, sid):
        return wf.step_state(self.state(), sid)["status"]

    def close(self):
        self._tmp.cleanup()


def quiet(fn, *a, **kw):
    buf = io.StringIO()
    with contextlib.redirect_stdout(buf):
        try:
            return fn(*a, **kw), buf.getvalue()
        except SystemExit as e:
            return e, buf.getvalue()


class RealManifestTest(unittest.TestCase):
    """本物の手順の一覧が、SKILL.md・チェックリスト・script・references と食い違っていない。"""

    def test_lint_is_clean(self):
        ctx = wf.Ctx(wf.repo_root(), "/nonexistent")
        self.assertEqual(wf.lint(ctx), [])

    def test_no_cycle(self):
        self.assertIsNone(wf.find_cycle(STEPS))

    def test_ids_unique_and_kinds(self):
        ids = [s.id for s in STEPS]
        self.assertEqual(len(ids), len(set(ids)))
        for s in STEPS:
            self.assertIn(s.kind, ("script", "hybrid", "ai"))
            if s.kind == "ai":
                self.assertEqual(s.cmds, ())

    def test_every_step_with_a_script_has_an_artifact_or_material(self):
        for s in STEPS:
            if s.kind == "hybrid":
                self.assertTrue(s.artifact and s.material or s.id in ("3",), s.id)


class LintTest(unittest.TestCase):
    def lint(self, steps):
        return wf.lint(wf.Ctx(wf.repo_root(), "/nonexistent", steps))

    def test_catches_unknown_dependency_and_missing_script(self):
        bad = (step("1", needs=("99",), cmds=(Cmd(("{py}", "{scripts}/no-such.py")),)),)
        text = "\n".join(self.lint(bad))
        self.assertIn("待ち先 99", text)
        self.assertIn("no-such.py", text)

    def test_catches_cycle(self):
        steps = (step("1", needs=("2",), cmds=(ok_cmd(),)), step("2", needs=("1",), cmds=(ok_cmd(),)))
        self.assertIn("輪", "\n".join(self.lint(steps)))

    def test_catches_skill_section_without_step(self):
        # 本物の SKILL.md には 2〜15 の節がある。手順が 1 つしか無い一覧では、残りが「一覧に無い」と出る
        out = "\n".join(self.lint((step("1", cmds=(ok_cmd(),)),)))
        self.assertIn("SKILL.md の「## 15.」に対応する手順が workflow_steps.py にありません", out)

    def test_hybrid_needs_artifact_and_ai_has_no_cmds(self):
        out = "\n".join(self.lint((step("1", "hybrid", cmds=(ok_cmd(),)), step("2", "ai", cmds=(ok_cmd(),)))))
        self.assertIn("hybrid には artifact が要る", out)
        self.assertIn("ai なのに cmds がある", out)


class OrderTest(unittest.TestCase):
    def setUp(self):
        self.steps = (
            step("1", cmds=(ok_cmd(),)),
            step("2", "ai", needs=("1",)),
            step("3", cmds=(ok_cmd(),), after=("2",)),
            step("4", cmds=(ok_cmd(),), where="mac", after=("3",)),
            step("5", cmds=(ok_cmd(),), after=("4",), needs=("1",)),
        )
        self.env = Env(self.steps)
        self.addCleanup(self.env.close)

    def mark(self, sid, status):
        state = self.env.state()
        state["steps"][sid] = {"status": status, "finished": wf.now()}
        self.env.ctx.save(state)

    def test_needs_waits_for_done_not_failed(self):
        self.assertEqual(wf.blockers(self.env.ctx, self.env.state(), self.steps[1]), ["1 が done になるのを待つ"])
        self.mark("1", "failed")
        self.assertTrue(wf.blockers(self.env.ctx, self.env.state(), self.steps[1]))
        self.mark("1", "done")
        self.assertEqual(wf.blockers(self.env.ctx, self.env.state(), self.steps[1]), [])

    def test_after_accepts_failed_and_skipped_and_other_machine(self):
        self.mark("1", "done")
        self.assertTrue(wf.blockers(self.env.ctx, self.env.state(), self.steps[2]))
        self.mark("2", "failed")
        self.assertEqual(wf.blockers(self.env.ctx, self.env.state(), self.steps[2]), [])
        # 4 は Mac の手順。クラウドでは「預ける」状態なので、5 は待たずに始められる
        self.assertEqual(wf.status_of(self.env.ctx, self.env.state(), self.steps[3]), "handoff")
        self.assertEqual(wf.blockers(self.env.ctx, self.env.state(), self.steps[4]), [])

    def test_classify_groups(self):
        got = wf.classify(self.env.ctx, self.env.state())
        self.assertEqual([s.id for s in got["run"]], ["1"])
        self.assertEqual([s.id for s in got["handoff"]], ["4"])
        self.assertEqual({s.id for s, _ in got["waiting"]}, {"2", "3", "5"})
        self.mark("1", "done")
        got = wf.classify(self.env.ctx, self.env.state())
        self.assertEqual([s.id for s in got["brief"]], ["2"])
        self.assertEqual([s.id for s in got["run"]], ["5"])

    def test_next_says_running_not_all_done(self):
        self.mark("1", "running")
        got = wf.classify(self.env.ctx, self.env.state())
        self.assertEqual([s.id for s in got["running"]], ["1"])

    def test_on_mac_the_mac_step_is_runnable(self):
        env = Env(self.steps, where="mac")
        self.addCleanup(env.close)
        self.assertEqual(env.status("4"), "pending")

    def test_run_refuses_mac_step_on_cloud_and_unmet_dependency(self):
        r, _ = quiet(wf.execute, self.env.ctx, "4", None)
        self.assertIsInstance(r, SystemExit)
        r, _ = quiet(wf.execute, self.env.ctx, "3", None)
        self.assertIsInstance(r, SystemExit)
        r, _ = quiet(wf.execute, self.env.ctx, "3", None, True)  # --ignore-deps
        self.assertTrue(r)

    def test_stale_when_the_refresh_step_finished_later(self):
        steps = (step("1", "hybrid", cmds=(ok_cmd(),), artifact="a.md", refresh_after=("2",)), step("2", cmds=(ok_cmd(),)))
        env = Env(steps)
        self.addCleanup(env.close)
        state = env.state()
        state["steps"]["1"] = {"status": "ran", "finished": "2026-01-01T00:00:00+09:00"}
        state["steps"]["2"] = {"status": "done", "finished": "2026-01-02T00:00:00+09:00"}
        self.assertEqual([(s.id, r) for s, r in wf.stale_steps(env.ctx, state)], [("1", "2")])


class ExecuteTest(unittest.TestCase):
    def test_script_pass_and_fail(self):
        env = Env((step("1", cmds=(ok_cmd(),)), step("2", cmds=(ok_cmd(1),), fail_priority=10), step("3", cmds=(ok_cmd(1),))))
        self.addCleanup(env.close)
        self.assertTrue(quiet(wf.execute, env.ctx, "1", None)[0])
        self.assertFalse(quiet(wf.execute, env.ctx, "2", None, True)[0])
        self.assertFalse(quiet(wf.execute, env.ctx, "3", None, True)[0])
        self.assertEqual((env.status("1"), env.status("2")), ("done", "failed"))
        self.assertIn("priority 10", env.state()["steps"]["2"]["note"])
        self.assertIn("材料が出なかった", env.state()["steps"]["3"]["note"])
        self.assertTrue((env.ctx.work / "1.log").exists())

    def test_ok_codes_and_stop_on_fail(self):
        env = Env((step("1", cmds=(ok_cmd(1, ok_codes=(0, 1)),)),
                   step("2", cmds=(ok_cmd(1), ok_cmd(0, out="second")), ),
                   step("3", cmds=(ok_cmd(1, stop_on_fail=False), ok_cmd(0, out="second")))))
        self.addCleanup(env.close)
        self.assertTrue(quiet(wf.execute, env.ctx, "1", None)[0])
        quiet(wf.execute, env.ctx, "2", None)
        self.assertNotIn("second", (env.ctx.work / "2.log").read_text())
        quiet(wf.execute, env.ctx, "3", None)
        self.assertIn("second", (env.ctx.work / "3.log").read_text())
        self.assertEqual(env.status("3"), "failed")  # 続きは走らせたが、落ちたことは残る

    def test_stdout_to_and_placeholders(self):
        env = Env((step("1", cmds=(Cmd((PY, "-c", "print('hi')"), stdout_to="{tmp}/out.txt"),)),
                   step("2", cmds=(Cmd((PY, "-c", "import sys; print(sys.argv[1:])", "{rd}", "{base_args}")),))))
        self.addCleanup(env.close)
        (env.rd / "tmp").mkdir(exist_ok=True)
        quiet(wf.execute, env.ctx, "1", None)
        self.assertEqual((env.rd / "tmp" / "out.txt").read_text().strip(), "hi")
        state = env.state()
        quiet(wf.execute, env.ctx, "2", "v0.4.0")
        self.assertIn("--base", (env.ctx.work / "2.log").read_text())
        self.assertIn("v0.4.0", (env.ctx.work / "2.log").read_text())
        quiet(wf.execute, env.ctx, "2", None)
        self.assertNotIn("--base", (env.ctx.work / "2.log").read_text())
        del state

    def test_missing_program_is_a_failure_not_a_crash(self):
        env = Env((step("1", cmds=(Cmd(("definitely-not-a-command-xyz",)),)),))
        self.addCleanup(env.close)
        self.assertFalse(quiet(wf.execute, env.ctx, "1", None)[0])
        self.assertEqual(env.status("1"), "failed")

    def test_script_artifact_is_checked_and_warns_collected(self):
        write = "import pathlib; pathlib.Path(r'{rd}/a.md').write_text('### [WARN / priority 8/10] t\\n\\n' + 'x'*60)"
        env = Env((step("1", cmds=(Cmd((PY, "-c", write)),), artifact="a.md"),))
        self.addCleanup(env.close)
        # {rd} は argv の置き換えの対象
        env.ctx.steps[0].cmds[0].argv  # noqa: B018
        quiet(wf.execute, env.ctx, "1", None)
        self.assertEqual(env.status("1"), "done")
        self.assertEqual(env.state()["steps"]["1"]["warns"], [{"priority": 8, "title": "t", "file": "a.md"}])

    def test_script_with_malformed_artifact_fails(self):
        write = "import pathlib; pathlib.Path(r'{rd}/a.md').write_text('### [WARN / p8] t\\n\\n' + 'x'*60)"
        env = Env((step("1", cmds=(Cmd((PY, "-c", write)),), artifact="a.md"),))
        self.addCleanup(env.close)
        quiet(wf.execute, env.ctx, "1", None)
        self.assertEqual(env.status("1"), "failed")
        self.assertIn("形に合わない", env.state()["steps"]["1"]["note"])


class JudgeTest(unittest.TestCase):
    def setUp(self):
        self.steps = (step("1", "hybrid", cmds=(ok_cmd(),), artifact="a.md", checklist="2"),
                      step("2", "ai", artifact="b.md"))
        self.env = Env(self.steps)
        self.addCleanup(self.env.close)

    def done(self, sid):
        class A:
            id, note = sid, ""
        return quiet(wf.cmd_done, self.env.ctx, A)

    def test_done_needs_material_first(self):
        r, out = self.done("1")
        self.assertIsInstance(r, SystemExit)
        quiet(wf.execute, self.env.ctx, "1", None)
        self.assertEqual(self.env.status("1"), "ran")

    def test_done_requires_artifact_without_todo_and_with_valid_warns(self):
        quiet(wf.execute, self.env.ctx, "1", None)
        self.assertEqual(self.done("1")[0], 1)
        (self.env.rd / "a.md").write_text("short")
        self.assertEqual(self.done("1")[0], 1)
        (self.env.rd / "a.md").write_text("# t\n\n" + "x" * 50 + "\n{TODO}")
        self.assertEqual(self.done("1")[0], 1)
        (self.env.rd / "a.md").write_text("# t\n\n" + "x" * 50 + "\n### [WARN / priority 3/10] ok\n\nd\n### [WARN / priority 9/10] big\n\nd\n")
        r, out = self.done("1")
        self.assertEqual(r, 0)
        self.assertEqual(self.env.status("1"), "done")
        self.assertEqual([w["priority"] for w in self.env.state()["steps"]["1"]["warns"]], [3, 9])
        self.assertIn("priority 7 以上 1 件", out)

    def test_ai_step_can_be_done_without_run(self):
        (self.env.rd / "b.md").write_text("x" * 60)
        self.assertEqual(self.done("2")[0], 0)

    def test_step_without_artifact_needs_its_checklist_filled(self):
        env = Env((step("2", "ai", checklist="2"),))
        self.addCleanup(env.close)
        A = type("A", (), {"id": "2", "note": "", "ignore_deps": False})
        r, out = quiet(wf.cmd_done, env.ctx, A)
        self.assertEqual(r, 1)
        self.assertIn("未記入", out)
        p = env.rd / "prerelease-check-list.md"
        import re
        p.write_text(re.sub(r"\{TODO\}", "済", p.read_text()))
        self.assertEqual(quiet(wf.cmd_done, env.ctx, A)[0], 0)

    def test_done_waits_for_needs(self):
        steps = (step("1", cmds=(ok_cmd(),)), step("2", "ai", needs=("1",), artifact="b.md"))
        env = Env(steps)
        self.addCleanup(env.close)
        (env.rd / "b.md").write_text("x" * 60)
        A = type("A", (), {"id": "2", "note": "", "ignore_deps": False})
        self.assertIsInstance(quiet(wf.cmd_done, env.ctx, A)[0], SystemExit)
        quiet(wf.execute, env.ctx, "1", None)
        self.assertEqual(quiet(wf.cmd_done, env.ctx, A)[0], 0)

    def test_script_step_cannot_be_marked_done_by_hand(self):
        env = Env((step("1", cmds=(ok_cmd(),)),))
        self.addCleanup(env.close)

        class A:
            id, note = "1", ""
        r, _ = quiet(wf.cmd_done, env.ctx, A)
        self.assertIsInstance(r, SystemExit)

    def test_touched_after_material(self):
        steps = (step("1", "hybrid", cmds=(ok_cmd(),), artifact="a.md", touched_after_material=True),)
        env = Env(steps)
        self.addCleanup(env.close)
        (env.rd / "a.md").write_text("x" * 60)
        quiet(wf.execute, env.ctx, "1", None)
        # 材料より前に書かれたまま（mtime を昔に）→ 判断が書かれていない
        import os
        os.utime(env.rd / "a.md", (0, 0))

        class A:
            id, note = "1", ""
        self.assertEqual(quiet(wf.cmd_done, env.ctx, A)[0], 1)
        (env.rd / "a.md").write_text("y" * 60)
        self.assertEqual(quiet(wf.cmd_done, env.ctx, A)[0], 0)

    def test_glob_artifact(self):
        steps = (step("1", "ai", artifact="x-*.md"),)
        env = Env(steps)
        self.addCleanup(env.close)

        class A:
            id, note = "1", ""
        self.assertEqual(quiet(wf.cmd_done, env.ctx, A)[0], 1)
        (env.rd / "x-core.md").write_text("z" * 60)
        self.assertEqual(quiet(wf.cmd_done, env.ctx, A)[0], 0)

    def test_parse_warns(self):
        text = "### [WARN / priority 10/10] 落ちた\n\n詳細\n### [WARN /priority 8] 崩れ\n## [WARN] 別の崩れ\n### 普通の見出し\n"
        got = wf.parse_warns(text)
        self.assertEqual(got[0], (10, "落ちた"))
        self.assertEqual([g[0] for g in got[1:]], [None, None])


class ChecklistTest(unittest.TestCase):
    def test_todos_by_section_and_skip(self):
        steps = (step("1", cmds=(ok_cmd(),), checklist="1"), step("2", "ai", checklist="2"),
                 step("9-1", cmds=(ok_cmd(),), checklist="9"), step("9-2", "ai", checklist="9"))
        env = Env(steps)
        self.addCleanup(env.close)
        todos = wf.checklist_todos(env.ctx, env.state())
        self.assertEqual(sorted(todos), ["2", "9"])
        self.assertEqual(len(todos["2"]), 3)  # 2 行 + memo の {TODO}
        # 節が 1 手順だけ → 節ごと 1 行になる
        quiet(wf.cmd_skip, env.ctx, type("A", (), {"id": "2", "reason": "翻訳は別の PR で"}))
        text = (env.rd / "prerelease-check-list.md").read_text()
        self.assertEqual(text.count("⏭ スキップ: 翻訳は別の PR で"), 1)
        self.assertNotIn("{TODO}", text.split("## 9.")[0])
        self.assertEqual(sorted(wf.checklist_todos(env.ctx, env.state())), ["9"])
        # 共有の節 → その手順の行だけ
        quiet(wf.cmd_skip, env.ctx, type("A", (), {"id": "9-2", "reason": "Mac に預けない"}))
        text = (env.rd / "prerelease-check-list.md").read_text()
        self.assertIn("- [x] 9-2 ⏭ スキップ: Mac に預けない", text)
        self.assertIn("- [ ] 9-1 通った: {TODO}", text)
        self.assertEqual(len(wf.checklist_todos(env.ctx, env.state())["9"]), 1)
        quiet(wf.cmd_skip, env.ctx, type("A", (), {"id": "9-1", "reason": "ここも飛ばす"}))
        self.assertNotIn("9", wf.checklist_todos(env.ctx, env.state()))

    def test_skip_needs_a_reason(self):
        env = Env((step("1", cmds=(ok_cmd(),)),))
        self.addCleanup(env.close)
        r, _ = quiet(wf.cmd_skip, env.ctx, type("A", (), {"id": "1", "reason": " "}))
        self.assertIsInstance(r, SystemExit)

    def test_missing_checklist_is_reported(self):
        env = Env((step("1", cmds=(ok_cmd(),)),))
        self.addCleanup(env.close)
        (env.rd / "prerelease-check-list.md").unlink()
        self.assertIn("(チェックリスト)", wf.checklist_todos(env.ctx, env.state()))


class GradleLockTest(unittest.TestCase):
    def test_locked_steps_never_overlap(self):
        script = "import time; time.sleep(0.4)"
        steps = (step("a", cmds=(Cmd((PY, "-c", script)),), locks=("gradle",)),
                 step("b", cmds=(Cmd((PY, "-c", script)),), locks=("gradle",)),
                 step("c", cmds=(Cmd((PY, "-c", script)),)),
                 step("d", cmds=(Cmd((PY, "-c", script)),), needs=("a",)))
        env = Env(steps)
        self.addCleanup(env.close)
        failed, _ = quiet(wf.run_all_scripts, env.ctx, None)
        self.assertEqual(failed, [])
        st = env.state()["steps"]
        self.assertEqual({k: v["status"] for k, v in st.items()}, {"a": "done", "b": "done", "c": "done", "d": "done"})
        a, b = st["a"], st["b"]
        first, second = (a, b) if a["started"] <= b["started"] else (b, a)
        self.assertLessEqual(first["finished"], second["started"])

    def test_failed_dependency_blocks_dependents_but_not_the_rest(self):
        steps = (step("a", cmds=(ok_cmd(1),)), step("b", cmds=(ok_cmd(),), needs=("a",)), step("c", cmds=(ok_cmd(),)))
        env = Env(steps)
        self.addCleanup(env.close)
        failed, _ = quiet(wf.run_all_scripts, env.ctx, None)
        self.assertEqual(failed, ["a"])
        self.assertEqual((env.status("a"), env.status("b"), env.status("c")), ("failed", "pending", "done"))


class ReportTest(unittest.TestCase):
    def setUp(self):
        self.steps = (step("1", cmds=(ok_cmd(),), checklist="1"),
                      step("2", "ai", checklist="2"),
                      step("9-1", cmds=(ok_cmd(1),), checklist="9", fail_priority=10),
                      step("9-2", "ai", where="mac", checklist="9"))
        self.env = Env(self.steps)
        self.addCleanup(self.env.close)

    def report(self, summary="一つ目の文です。二つ目の文です。三つ目の文です。", **kw):
        args = type("A", (), {"summary": summary, "summary_file": None, "ack_decisions": True, **kw})
        return quiet(wf.cmd_report, self.env.ctx, args)

    def finish_everything(self):
        quiet(wf.execute, self.env.ctx, "1", None)
        quiet(wf.execute, self.env.ctx, "9-1", None, True)  # 落ちる
        quiet(wf.cmd_skip, self.env.ctx, type("A", (), {"id": "2", "reason": "テストで飛ばす"}))
        quiet(wf.cmd_skip, self.env.ctx, type("A", (), {"id": "9-2", "reason": "Mac が無い"}))
        p = self.env.rd / "prerelease-check-list.md"
        import re
        p.write_text(re.sub(r"\{TODO[^}]*\}", "x", p.read_text()))
        (self.env.rd / "TODO.html").write_text('<div class="item" data-id="a"></div><div class="item" data-id="b"></div>')
        (self.env.rd / "release-note.md").write_text("n")

    def test_blocked_until_every_step_is_finished(self):
        r, out = self.report()
        self.assertEqual(r, 1)
        self.assertIn("未着手", out)
        self.assertIn("TODO.html がありません", out)

    def test_summary_rules(self):
        self.assertIsNone(wf.validate_summary("一つ目。二つ目。三つ目。"))
        self.assertIn("1〜5 文", wf.validate_summary("あ。い。う。え。お。か。"))
        self.assertIn("100 字", wf.validate_summary("あ" * 101 + "。"))
        self.finish_everything()
        r, out = self.report(summary="あ" * 101 + "。")
        self.assertEqual(r, 1)
        r, out = self.report(summary=None)
        self.assertIn("--summary", out)

    def test_report_format_with_failure_as_important_warning(self):
        self.finish_everything()
        r, out = self.report()
        self.assertEqual(r, 0, out)
        self.assertTrue(out.startswith("⚠️ リリース前チェック完了"))
        self.assertIn("## ⚠️ 重要な警告", out)
        self.assertIn("### 9-1 手順 9-1 が落ちた", out)
        self.assertIn("priority 10/10", out)
        self.assertIn("TODO: file://", out)
        self.assertIn("（2 件）", out)
        self.assertIn("## 軽微な警告", out)
        self.assertIn("過去の判断どおりで出さなかったもの: 3 件", out)
        self.assertTrue((self.env.rd / "index.html").exists())
        self.assertIn("9-1", (self.env.rd / "index.html").read_text(encoding="utf-8"))
        self.assertTrue((self.env.ctx.work / "final-report.md").exists())

    def test_failed_material_blocks_the_report(self):
        steps = (step("1", "hybrid", cmds=(ok_cmd(1),), artifact="a.md"),)
        env = Env(steps, checklist="# c\n")
        self.addCleanup(env.close)
        quiet(wf.execute, env.ctx, "1", None)
        (env.rd / "TODO.html").write_text("")
        args = type("A", (), {"summary": "一文です。", "summary_file": None, "ack_decisions": True})
        r, out = quiet(wf.cmd_report, env.ctx, args)
        self.assertEqual(r, 1)
        self.assertIn("材料が出ませんでした", out)

    def test_clean_report_has_no_warning_section(self):
        steps = (step("1", cmds=(ok_cmd(),), checklist="1"),)
        env = Env(steps, checklist="# c\n\n## 1. a\n\n- [ ] ok\n")
        self.addCleanup(env.close)
        quiet(wf.execute, env.ctx, "1", None)
        (env.rd / "TODO.html").write_text("")
        args = type("A", (), {"summary": "一文です。", "summary_file": None, "ack_decisions": True})
        r, out = quiet(wf.cmd_report, env.ctx, args)
        self.assertEqual(r, 0, out)
        self.assertTrue(out.startswith("✅ リリース前チェック完了"))
        self.assertNotIn("重要な警告", out)

    def test_stale_material_blocks_report(self):
        steps = (step("1", "hybrid", cmds=(ok_cmd(),), artifact="a.md", refresh_after=("2",)), step("2", cmds=(ok_cmd(),)))
        env = Env(steps, checklist="# c\n")
        self.addCleanup(env.close)
        state = env.state()
        state["steps"]["1"] = {"status": "done", "finished": "2026-01-01T00:00:00+09:00"}
        state["steps"]["2"] = {"status": "done", "finished": "2026-01-02T00:00:00+09:00"}
        env.ctx.save(state)
        (env.rd / "TODO.html").write_text("")
        args = type("A", (), {"summary": "一文です。", "summary_file": None, "ack_decisions": True})
        r, out = quiet(wf.cmd_report, env.ctx, args)
        self.assertEqual(r, 1)
        self.assertIn("材料が 2 より前", out)


class BriefAndHandoffTest(unittest.TestCase):
    def test_brief_lists_reads_material_artifact_and_warn_format(self):
        s = [x for x in STEPS if x.id == "3"][0]
        env = Env(STEPS)
        self.addCleanup(env.close)
        text = wf.make_brief(env.ctx, env.state(), s)
        for needle in ("references/visibility.md", "decisions/api.md", "decisions/README.md", "visibility-check.md",
                       "public / internal-api / experimental-api", "### [WARN / priority 10/10]", "workflow.py done 3"):
            self.assertIn(needle, text)

    def test_brief_shows_the_checklist_lines_to_fill(self):
        steps = (step("2", "ai", checklist="2"),)
        env = Env(steps)
        self.addCleanup(env.close)
        text = wf.make_brief(env.ctx, env.state(), steps[0])
        self.assertIn("チェックリスト（節 2）に書く欄", text)
        self.assertIn("- 訳した: {TODO}", text)

    def test_handoff_lists_mac_steps_and_record_commands(self):
        env = Env(STEPS)
        self.addCleanup(env.close)
        _, out = quiet(wf.cmd_handoff, env.ctx, None)
        for needle in ("10-2", "9-2", "run 10-1 10-2 10-5 10-7 --ignore-deps", "record 10-2 --status done|failed"):
            self.assertIn(needle, out)
        self.assertTrue((env.ctx.work / "handoff-mac.md").exists())

    def test_record_copies_the_artifact_and_marks_status(self):
        env = Env((step("1", cmds=(ok_cmd(),), where="mac", artifact="m.md"),))
        self.addCleanup(env.close)
        src = env.root / "from-mac.md"
        src.write_text("### [WARN / priority 10/10] 落ちた\n\n" + "x" * 50)
        args = type("A", (), {"id": "1", "status": "failed", "artifact": str(src), "note": "Mac で実行"})
        r, _ = quiet(wf.cmd_record, env.ctx, args)
        self.assertEqual(r, 0)
        self.assertEqual(env.status("1"), "failed")
        self.assertEqual(env.state()["steps"]["1"]["warns"][0]["priority"], 10)
        self.assertTrue((env.rd / "m.md").exists())


class ServeTest(unittest.TestCase):
    def test_detached_server_is_waited_for_and_stopped(self):
        import socket
        with socket.socket() as sk:
            sk.bind(("127.0.0.1", 0))
            port = sk.getsockname()[1]
        serve = Cmd((PY, "-m", "http.server", str(port), "--bind", "127.0.0.1"), detach=True, ready_url=f"http://127.0.0.1:{port}/")
        env = Env((step("1", cmds=(serve,)),))
        self.addCleanup(env.close)
        self.addCleanup(wf.stop_serve, env.ctx)
        r, _ = quiet(wf.execute, env.ctx, "1", None)
        self.assertTrue(r)
        self.assertTrue((env.ctx.work / "serve.pid").exists())
        import urllib.request
        self.assertEqual(urllib.request.urlopen(f"http://127.0.0.1:{port}/", timeout=3).status, 200)
        self.assertTrue(wf.stop_serve(env.ctx))
        self.assertFalse((env.ctx.work / "serve.pid").exists())
        import time
        time.sleep(0.5)
        with self.assertRaises(Exception):
            urllib.request.urlopen(f"http://127.0.0.1:{port}/", timeout=1)

    def test_a_server_that_dies_at_once_is_a_failure(self):
        env = Env((step("1", cmds=(Cmd((PY, "-c", "import sys; sys.exit(3)"), detach=True, ready_url="http://127.0.0.1:9/"),)),))
        self.addCleanup(env.close)
        self.assertFalse(quiet(wf.execute, env.ctx, "1", None)[0])


class StateTest(unittest.TestCase):
    def test_state_roundtrip_is_json(self):
        env = Env((step("1", cmds=(ok_cmd(),)),))
        self.addCleanup(env.close)
        quiet(wf.execute, env.ctx, "1", None)
        data = json.loads(env.ctx.state_path.read_text())
        self.assertEqual(data["steps"]["1"]["status"], "done")

    def test_missing_state_tells_how_to_start(self):
        env = Env((step("1"),))
        self.addCleanup(env.close)
        env.ctx.state_path.unlink()
        r, _ = quiet(env.ctx.load)
        self.assertIsInstance(r, SystemExit)
        self.assertIn("start", str(r))


if __name__ == "__main__":
    unittest.main()

#!/usr/bin/env python3
"""check-component-coverage.py のテスト。
リポジトリの直下で: python3 -m unittest discover -s .claude/skills/prerelease/scripts -p 'test_*.py'"""
import importlib.util
import json
import sys
import tempfile
import textwrap
import unittest
from pathlib import Path

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
REPO = HERE.parents[3]

spec = importlib.util.spec_from_file_location("check_component_coverage", HERE / "check-component-coverage.py")
S = importlib.util.module_from_spec(spec)
spec.loader.exec_module(S)

COMPONENTS = ["core/DSL", "json", "docs"]
BENCH = textwrap.dedent("""\
    # benchmark

    | コンポーネント | 入口 | 場所 | ベンチ | 測らない理由 | 確認した版 |
    |---|---|---|---|---|---|
    | core/DSL | 定義 | `core/src/main/dsl` | `LayoutBench` | | v0.5.0 |
    | json | `jsonFileContent { }` | `json/src/main` | なし | 読むだけ | 未確認 |
    | docs | サイト | `docs`・`README.md` | なし | 実行時間に関わらない | v0.5.0 |
    """)
HEADER = "| コンポーネント | テスト | サンプル | 見本 | 探索 | 確認した版 |\n|---|---|---|---|---|---|\n"
ROWS = textwrap.dedent("""\
    | core/DSL | `core/src/test` | `sample/jvm` | `core/golden` | `core` | v0.5.0 |
    | json | `json/src/test` | 未整備: サンプルに出ない | なし: 文面を比べるだけ | `file-content` | v0.5.0 |
    | docs | `docs/test` | なし: 参照する側 | なし: 手順 6 が撮る | `docs` | 未確認 |
    """)


def repository(tmp, rows=ROWS, components=COMPONENTS, bench=BENCH):
    root = Path(tmp)
    for d in ("core/src/main/dsl", "core/src/test", "core/golden", "json/src/main", "json/src/test", "docs/test",
              "sample/jvm", "benchmark", "gradle", ".github", ".claude/skills/prerelease/references/exploratory"):
        (root / d).mkdir(parents=True, exist_ok=True)
    (root / "README.md").write_text("x", encoding="utf-8")
    (root / "gradle/libs.versions.toml").write_text('[versions]\nkatachi = "0.5.0"\n', encoding="utf-8")
    (root / ".github/labels.json").write_text(
        json.dumps([{"name": f"影響:{c}"} for c in components] + [{"name": "規模:S"}]), encoding="utf-8")
    (root / "benchmark/README.md").write_text(bench, encoding="utf-8")
    for c in ("core", "file-content", "docs"):
        (root / S.CHARTERS / f"{c}.md").write_text("# チャーター: x\n", encoding="utf-8")
    (root / S.TABLE).write_text("# x\n\n## 表\n\n" + HEADER + rows, encoding="utf-8")
    # 実物の `benchmark/README.md` の検査（CI）は別。ここはテーブルを読むだけなので、ベンチの実在は要らない
    (root / ".github/scripts").mkdir(exist_ok=True)
    (root / ".github/scripts/check-benchmark-coverage.py").write_text(
        (REPO / ".github/scripts/check-benchmark-coverage.py").read_text(encoding="utf-8"), encoding="utf-8")
    return root


def run(tmp, changes=None, added=None, **kwargs):
    return S.check(repository(tmp, **kwargs), base="v0.5.0", changes=changes or {}, added=added or [], subjects={})


class Table(unittest.TestCase):
    def problems(self, **kwargs):
        with tempfile.TemporaryDirectory() as tmp:
            return run(tmp, **kwargs)["problems"]

    def test_matching_table_has_no_problem(self):
        self.assertEqual(self.problems(), [])

    def test_a_component_without_a_row_and_a_row_without_a_label(self):
        found = self.problems(rows=ROWS.replace("| docs |", "| ghost |"))
        self.assertTrue(any("A-1" in m and "「docs」" in m and "行が無い" in m for m in found), found)
        self.assertTrue(any("A-1" in m and "「ghost」" in m for m in found), found)

    def test_a_row_twice(self):
        found = self.problems(rows=ROWS + ROWS.splitlines()[0] + "\n")
        self.assertTrue(any("A-1" in m and "2 つ" in m for m in found), found)

    def test_a_cell_is_a_path_none_or_gap(self):
        found = self.problems(rows=ROWS.replace("`sample/jvm`", "あとで決める"))
        self.assertTrue(any("A-2" in m and "サンプル" in m for m in found), found)

    def test_none_and_gap_need_a_reason(self):
        found = self.problems(rows=ROWS.replace("未整備: サンプルに出ない", "未整備:").replace("なし: 参照する側", "なし:"))
        self.assertEqual(len([m for m in found if "A-2" in m]), 2, found)

    def test_a_path_and_a_charter_that_do_not_exist(self):
        found = self.problems(rows=ROWS.replace("`sample/jvm`", "`sample/nowhere`").replace("`file-content`", "`ghost`"))
        self.assertTrue(any("A-3" in m and "sample/nowhere" in m for m in found), found)
        self.assertTrue(any("A-3" in m and "ghost" in m for m in found), found)

    def test_a_glob_path_needs_a_match(self):
        self.assertEqual(self.problems(rows=ROWS.replace("`core/golden`", "`core/*`")), [])
        self.assertTrue(any("A-3" in m for m in self.problems(rows=ROWS.replace("`core/golden`", "`core/none-*`"))))

    def test_version_form(self):
        found = self.problems(rows=ROWS.replace("| 未確認 |", "| 0.5 |"))
        self.assertTrue(any("A-4" in m and "0.5" in m for m in found), found)

    def test_a_pipe_in_backticks_does_not_split_a_cell(self):
        self.assertEqual(S.split_cells("| a | `x | y` | b |"), ["a", "`x | y`", "b"])


class Changes(unittest.TestCase):
    def report(self, changes, added=(), **kwargs):
        with tempfile.TemporaryDirectory() as tmp:
            return run(tmp, changes=changes, added=list(added), **kwargs)["report"]

    def test_nothing_changed(self):
        report = self.report({})
        self.assertEqual(report["core/DSL"]["verdict"], "変更なし")
        self.assertEqual(report["docs"]["verdict"], "変更なし（確認した版を上げてよい）")

    def test_body_changed_with_its_test(self):
        d = self.report({"core/src/main/dsl/A.kt": (10, 2), "core/src/test/ASpec.kt": (5, 0)})["core/DSL"]
        self.assertEqual((len(d["body"]), d["lines"], len(d["test"])), (1, (10, 2), 1))
        self.assertEqual((d["verdict"], d["need"]), ("揃っている", []))

    def test_body_changed_without_a_test_needs_a_look(self):
        d = self.report({"core/src/main/dsl/A.kt": (10, 2)})["core/DSL"]
        self.assertEqual(d["verdict"], "**要確認**")
        self.assertTrue(any("テストは 1 つも変わっていない" in m for m in d["need"]), d["need"])

    def test_a_new_declaration_needs_the_sample_to_change(self):
        changes = {"core/src/main/dsl/A.kt": (10, 0), "core/src/test/ASpec.kt": (5, 0)}
        d = self.report(changes, added=["core/src/main/dsl/A.kt"])["core/DSL"]
        self.assertTrue(any("サンプルは変わっていない" in m for m in d["need"]), d["need"])
        d = self.report({**changes, "sample/jvm/src/Main.kt": (3, 0)}, added=["core/src/main/dsl/A.kt"])["core/DSL"]
        self.assertEqual(d["need"], [])

    def test_generated_files_of_a_sample_are_not_a_sample_change(self):
        changes = {"core/src/main/dsl/A.kt": (10, 0), "core/src/test/ASpec.kt": (5, 0), "sample/jvm/docs/x.md": (1, 0),
                   "sample/jvm/snapshots/layout.txt": (1, 0)}
        d = self.report(changes, added=["core/src/main/dsl/A.kt"])["core/DSL"]
        self.assertEqual(d["sample"], [])
        self.assertTrue(d["need"])

    def test_a_gap_is_named_when_the_component_grows(self):
        changes = {"json/src/main/Json.kt": (10, 0), "json/src/test/JsonSpec.kt": (5, 0)}
        d = self.report(changes, added=["json/src/main/Json.kt"])["json"]
        self.assertEqual(d["verdict"], "**要確認**")
        self.assertTrue(any("サンプルが未整備" in m for m in d["need"]), d["need"])

    def test_a_golden_is_not_a_body_change_but_shows_in_the_show_column(self):
        d = self.report({"core/golden/a.json": (1, 1)})["core/DSL"]
        self.assertEqual((d["body"], len(d["show"])), ([], 1))

    def test_module_files_beside_src_count_for_the_module(self):
        d = self.report({"json/build.gradle.kts": (1, 0), "json/Module.md": (1, 0)})["json"]
        self.assertEqual(len(d["body"]), 2)

    def test_the_longest_place_wins(self):
        self.assertEqual(S.owner_of("core/src/main/dsl/A.kt", {"a": ["core"], "b": ["core/src/main/dsl"]}), "b")

    def test_an_unreviewed_row_whose_component_changed(self):
        d = self.report({"docs/page.mdx": (1, 0), "docs/test/a.test.ts": (1, 0)})["docs"]
        self.assertTrue(any("未確認" in m for m in d["need"]), d["need"])

    def test_files_outside_every_place_are_listed(self):
        with tempfile.TemporaryDirectory() as tmp:
            text = run(tmp, changes={"build.gradle.kts": (1, 0), "tool/x.sh": (1, 0)})["text"]
        self.assertIn("2 ファイル", text)
        self.assertIn("`build.gradle.kts`", text)

    def test_the_gaps_are_listed_whatever_changed(self):
        with tempfile.TemporaryDirectory() as tmp:
            text = run(tmp)["text"]
        self.assertIn("- json のサンプル: サンプルに出ない", text)


class RealRepository(unittest.TestCase):
    def test_the_real_table_matches_the_repository(self):
        self.assertEqual(S.check(REPO, base="v0.5.0", changes={}, added=[], subjects={})["problems"], [])


if __name__ == "__main__":
    unittest.main()

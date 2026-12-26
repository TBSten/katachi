#!/usr/bin/env python3
"""check-ide-screens.py のテスト。
リポジトリの直下で: python3 -m unittest discover -s .claude/skills/prerelease/scripts -p 'test_*.py'"""
import importlib.util
import sys
import tempfile
import textwrap
import unittest
from pathlib import Path

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
REPO = HERE.parents[3]

spec = importlib.util.spec_from_file_location("check_ide_screens", HERE / "check-ide-screens.py")
S = importlib.util.module_from_spec(spec)
spec.loader.exec_module(S)

HEADER = "| 入口 | 画面・状態 | コード | 見せ方 | 理由・メモ | 確認した版 |\n|---|---|---|---|---|---|\n"
ROWS = textwrap.dedent("""\
    | `ToolFactory` | 一覧 | `plugin/src/main/kotlin` | `preview:list-*`・`smoke:GutterSmokeTest/1-gutter`・`smoke:GutterSmokeTest/2-frame` | | v0.5.0 |
    | `ThingDialog` | 質問 | `plugin/src/main/kotlin` | 未撮影 | 開いて shot する | 未確認 |
    | `McpSet` | MCP | `plugin/src/main/kotlin` | なし | 画面が無い | v0.5.0 |
    """)
SKIPS = "| 入口 | 理由 |\n|---|---|\n| `Watcher` | 見張るだけ |\n"
PLUGIN_XML = """<idea-plugin><!-- <extensions implementation="x.Commented"/> -->
<extensions><toolWindow id="katachi" factoryClass="x.ToolFactory"/><vfs.asyncListener implementation="x.Watcher"/></extensions></idea-plugin>"""
MCP_XML = '<idea-plugin><extensions><mcpServer.mcpToolset implementation="x.McpSet"/></extensions></idea-plugin>'
DIALOG = "class ThingDialog(\n    private val project: Project,\n) : DialogWrapper(project) {}\n"
SMOKE = '@Test fun a() { bridge.shot(ide.screenshots, "1-gutter"); println(bridge.screenshotFrame(shots.resolve("2-frame.png").toString())) }\n'


def repository(tmp, rows=ROWS, skips=SKIPS, scenarios=("list-basic",), shots=SMOKE):
    root = Path(tmp)
    plugin = root / "katachi-intellij-plugin"
    for d in ("src/main/resources/META-INF", "src/main/kotlin/x", "src/preview/kotlin", "src/integrationTest/kotlin"):
        (plugin / d).mkdir(parents=True, exist_ok=True)
    (root / "plugin/src/main/kotlin").mkdir(parents=True)
    (root / "gradle").mkdir()
    (root / "gradle/libs.versions.toml").write_text('[versions]\nkatachiIntellij = "0.5.0"\n', encoding="utf-8")
    (plugin / "src/main/resources/META-INF/plugin.xml").write_text(PLUGIN_XML, encoding="utf-8")
    (plugin / "src/main/resources/META-INF/katachi-mcp.xml").write_text(MCP_XML, encoding="utf-8")
    (plugin / "src/main/kotlin/x/ThingDialog.kt").write_text(DIALOG, encoding="utf-8")
    (plugin / "src/main/kotlin/x/ToolFactory.kt").write_text("class ToolFactory\n", encoding="utf-8")
    (plugin / "src/main/kotlin/x/Watcher.kt").write_text("class Watcher\nclass McpSet\n", encoding="utf-8")
    (plugin / "src/preview/kotlin/Scenarios.kt").write_text("".join(f'val a = Scenario("{s}", state)\n' for s in scenarios), encoding="utf-8")
    (plugin / "src/integrationTest/kotlin/GutterSmokeTest.kt").write_text(shots, encoding="utf-8")
    (plugin / "SCREENS.md").write_text(
        "# x\n\n## 画面の一覧\n\n" + HEADER + rows + "\n## 画面に出ない入口\n\n" + skips, encoding="utf-8")
    return root


class Table(unittest.TestCase):
    def problems(self, **kwargs):
        with tempfile.TemporaryDirectory() as tmp:
            return S.check(repository(tmp, **kwargs), base="none")["problems"]

    def test_matching_table_has_no_problem(self):
        self.assertEqual(self.problems(), [])

    def test_split_row_keeps_a_pipe_in_a_cell(self):
        self.assertEqual(S.split_row("| `a \\| b` | c |"), ["`a | b`", "c"])

    def test_entry_not_in_the_table(self):
        found = self.problems(rows=ROWS.replace("`ThingDialog`", "`Other`"))
        self.assertTrue(any("A-1" in m and "ThingDialog" in m for m in found), found)
        self.assertTrue(any("A-2" in m and "Other" in m for m in found), found)

    def test_commented_out_entry_is_not_an_entry(self):
        self.assertFalse(any("Commented" in m for m in self.problems()))

    def test_preview_that_matches_nothing_and_a_scenario_nobody_lists(self):
        found = self.problems(scenarios=("other-one",))
        self.assertTrue(any("A-3" in m and "list-*" in m for m in found), found)
        self.assertTrue(any("A-3" in m and "other-one" in m for m in found), found)

    def test_smoke_image_that_is_gone_and_an_image_nobody_lists(self):
        found = self.problems(shots='@Test fun a() { bridge.shot(d, "9-new") }\n')
        self.assertTrue(any("A-4" in m and "1-gutter" in m for m in found), found)
        self.assertTrue(any("A-4" in m and "9-new" in m for m in found), found)

    def test_template_in_an_image_name_becomes_a_glob(self):
        shots = '@Test fun a() { bridge.shot(d, "1-gutter"); bridge.shot(d, "5-off-${i + 1}") }\n'
        found = self.problems(shots=shots)
        self.assertEqual([m for m in found if "5-off" not in m], [])
        self.assertTrue(any("5-off-*" in m for m in found), found)

    def test_none_and_not_shot_need_a_note(self):
        found = self.problems(rows=ROWS.replace("| 未撮影 | 開いて shot する |", "| 未撮影 | |").replace("| なし | 画面が無い |", "| なし | |"))
        self.assertEqual(len([m for m in found if "A-5" in m]), 2, found)

    def test_version_form_and_path(self):
        found = self.problems(rows=ROWS.replace("| 未確認 |", "| 0.5 |").replace("`plugin/src/main/kotlin` | なし", "`nowhere` | なし"))
        self.assertTrue(any("A-6" in m and "0.5" in m for m in found), found)
        self.assertTrue(any("A-6" in m and "nowhere" in m for m in found), found)

    def test_a_skipped_entry_needs_a_reason(self):
        found = self.problems(skips="| 入口 | 理由 |\n|---|---|\n| `Watcher` | |\n")
        self.assertTrue(any("A-5" in m and "Watcher" in m for m in found), found)


class RealRepository(unittest.TestCase):
    def test_the_real_table_matches_the_code(self):
        self.assertEqual(S.check(REPO)["problems"], [])


if __name__ == "__main__":
    unittest.main()

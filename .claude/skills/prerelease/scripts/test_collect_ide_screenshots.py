#!/usr/bin/env python3
"""collect-ide-screenshots.py のテスト。
リポジトリの直下で: python3 -m unittest discover -s .claude/skills/prerelease/scripts -p 'test_*.py'"""
import importlib.util
import shutil
import sys
import tempfile
import textwrap
import unittest
from pathlib import Path

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
REPO = HERE.parents[3]

spec = importlib.util.spec_from_file_location("collect_ide_screenshots", HERE / "collect-ide-screenshots.py")
S = importlib.util.module_from_spec(spec)
spec.loader.exec_module(S)

HEADER = "| 名前 | 元の絵 | 写すもの | 撮った版 |\n|---|---|---|---|\n"
ROWS = textwrap.dedent("""\
    | `list` | `preview:list-basic` | 一覧 | 未撮影 |
    | `gutter` | `smoke:GutterSmokeTest/1-gutter` | ◆ | v0.4.0 |
    """)


def repository(tmp, rows=ROWS, images=("gutter",), scenarios=("list-basic",)):
    root = Path(tmp)
    plugin = root / "katachi-intellij-plugin"
    for d in ("src/preview/kotlin", "src/integrationTest/kotlin", "screenshots", "src/main/resources/META-INF", "src/main/kotlin"):
        (plugin / d).mkdir(parents=True, exist_ok=True)
    (root / "gradle").mkdir()
    (root / "gradle/libs.versions.toml").write_text('[versions]\nkatachiIntellij = "0.6.0"\n', encoding="utf-8")
    (root / ".claude/skills/prerelease/scripts").mkdir(parents=True)
    shutil.copyfile(HERE / "check-ide-screens.py", root / ".claude/skills/prerelease/scripts/check-ide-screens.py")
    (plugin / "src/preview/kotlin/Scenarios.kt").write_text("".join(f'val a = Scenario("{s}", state)\n' for s in scenarios), encoding="utf-8")
    (plugin / "src/integrationTest/kotlin/GutterSmokeTest.kt").write_text('@Test fun a() { bridge.shot(d, "1-gutter") }\n', encoding="utf-8")
    for name in images:
        (plugin / "screenshots" / f"{name}.png").write_bytes(b"png")
    (plugin / "screenshots/README.md").write_text("# x\n\n" + HEADER + rows, encoding="utf-8")
    return root


class Manifest(unittest.TestCase):
    def problems(self, **kwargs):
        with tempfile.TemporaryDirectory() as tmp:
            return S.check(repository(tmp, **kwargs))["problems"]

    def test_matching_manifest_has_no_problem(self):
        self.assertEqual(self.problems(), [])

    def test_name_and_source_form(self):
        found = self.problems(rows=ROWS.replace("`list`", "`List_1`").replace("`preview:list-basic`", "`list-basic`"))
        self.assertTrue(any("A-1" in m and "List_1" in m for m in found), found)
        self.assertTrue(any("A-1" in m and "list-basic" in m for m in found), found)

    def test_images_need_the_png_declaration_in_the_role(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = repository(tmp)
            role = root / S.ROLE_FILE
            role.parent.mkdir(parents=True)
            role.write_text('"screenshots" / "README.md".file()\n', encoding="utf-8")
            self.assertTrue(any("A-5" in m for m in S.check(root)["problems"]))
            role.write_text('"screenshots" / "*.png".file()\n', encoding="utf-8")
            self.assertEqual(S.check(root)["problems"], [])

    def test_a_name_twice(self):
        self.assertTrue(any("2 つ" in m for m in self.problems(rows=ROWS + "| `gutter` | `preview:list-basic` | x | 未撮影 |\n")))

    def test_a_source_that_does_not_exist(self):
        found = self.problems(rows=ROWS.replace("list-basic", "gone").replace("1-gutter", "9-gone"))
        self.assertTrue(any("A-2" in m and "preview:gone" in m for m in found), found)
        self.assertTrue(any("A-2" in m and "9-gone" in m for m in found), found)

    def test_version_form(self):
        self.assertTrue(any("A-3" in m for m in self.problems(rows=ROWS.replace("v0.4.0", "0.4"))))

    def test_a_taken_picture_needs_its_file_and_a_file_needs_its_row(self):
        found = self.problems(images=("list", "stray"))
        self.assertTrue(any("A-4" in m and "gutter.png が無い" in m for m in found), found)
        self.assertTrue(any("A-4" in m and "list" in m and "未撮影" in m for m in found), found)
        self.assertTrue(any("A-4" in m and "stray.png" in m for m in found), found)


class Collect(unittest.TestCase):
    def test_collect_copies_what_the_build_has_and_raises_the_version(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = repository(tmp)
            plugin = root / "katachi-intellij-plugin"
            (plugin / "build/preview").mkdir(parents=True)
            (plugin / "build/preview/list-basic.png").write_bytes(b"new-list")
            out = S.check(root, do_collect=True)
            self.assertEqual(out["collected"], (["list"], ["gutter"]))  # smoke の画像は build に無いので飛ばす
            self.assertEqual((plugin / "screenshots/list.png").read_bytes(), b"new-list")
            manifest = (plugin / "screenshots/README.md").read_text(encoding="utf-8")
            self.assertIn("| list | preview:list-basic | 一覧 | v0.6.0 |", manifest.replace("`", ""))
            self.assertIn("v0.4.0", manifest)  # 置けなかった行の版は変えない
            self.assertEqual(out["problems"], [])

    def test_the_newest_smoke_image_wins(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = repository(tmp)
            old = root / "katachi-intellij-plugin/build/integrationTest/A/screenshots/1-gutter.png"
            new = root / "katachi-intellij-plugin/build/integrationTestAndroidStudio/B/screenshots/1-gutter.png"
            for p, data in ((old, b"old"), (new, b"new")):
                p.parent.mkdir(parents=True)
                p.write_bytes(data)
            import os
            os.utime(old, (1, 1))
            self.assertEqual(S.find_source(root, "smoke:GutterSmokeTest/1-gutter"), new)


class RealRepository(unittest.TestCase):
    def test_the_real_manifest_matches_the_code(self):
        self.assertEqual(S.check(REPO)["problems"], [])


if __name__ == "__main__":
    unittest.main()

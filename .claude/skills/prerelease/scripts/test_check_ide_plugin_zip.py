"""check-ide-plugin-zip.py のテスト（小さな木を作って、通る形と食い違いの形を確かめる）。標準ライブラリだけ。"""
import importlib.util
import sys
import tempfile
import unittest
from pathlib import Path

sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("zipcheck", Path(__file__).resolve().parent / "check-ide-plugin-zip.py")
zc = importlib.util.module_from_spec(spec)
spec.loader.exec_module(zc)

TOML = '[versions]\nkatachi = "0.6.0"\nkatachiIntellij = "0.6.0"\n'
GRADLE = '''version = katachiLibs.versions.katachiIntellij.get()
intellijPlatform { pluginConfiguration { ideaVersion { sinceBuild = "261"
    untilBuild = provider { null } } } }
'''
PUBLISH = 'zip="katachi-intellij-plugin/build/distributions/katachi-intellij-plugin-${version}.zip"\nsed -n \'s/^katachiIntellij = //p\'\n'
XML = '''<idea-plugin>
<description><![CDATA[
<p><b>Experimental.</b> It is distributed as a zip; install with Settings &gt; Plugins &gt; Install Plugin from Disk.</p>
<p>Needs the katachi Gradle plugin 0.2.0 or later.</p>
]]></description>
<change-notes><![CDATA[
<p>0.6.0 (with katachi 0.6.0):</p>
<ul><li>x</li></ul>
<p>0.5.0 (with katachi 0.5.0):</p>
]]></change-notes>
</idea-plugin>
'''


def tree(root, toml=TOML, gradle=GRADLE, publish=PUBLISH, xml=XML):
    for rel, text in (("gradle/libs.versions.toml", toml), ("katachi-intellij-plugin/build.gradle.kts", gradle),
                      (".github/workflows/publish.yml", publish), (zc.PLUGIN_XML, xml)):
        p = Path(root) / rel
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(text, encoding="utf-8")


class ZipCheckTest(unittest.TestCase):
    def run_check(self, **kw):
        with tempfile.TemporaryDirectory() as d:
            tree(d, **kw)
            # git の無い木: 基準の比較は飛ばされる
            return zc.check(d, base="v0.0.0")

    def test_clean_tree_has_no_warning(self):
        rows, warns = self.run_check()
        self.assertEqual(warns, [])
        self.assertTrue(all(ok for ok, _ in rows))

    def titles(self, **kw):
        return " / ".join(t for t, _ in self.run_check(**kw)[1])

    def test_change_notes_not_updated_after_bump(self):
        self.assertIn("先頭の版が katachiIntellij と違う", self.titles(toml=TOML.replace('katachiIntellij = "0.6.0"', 'katachiIntellij = "0.7.0"')))

    def test_change_notes_with_old_katachi(self):
        self.assertIn("katachi の版が今回の版と違う", self.titles(toml=TOML.replace('katachi = "0.6.0"', 'katachi = "0.7.0"')))

    def test_description_mentions_a_future_version(self):
        self.assertIn("未来の版", self.titles(xml=XML.replace("0.2.0 or later", "0.9.0 or later")))

    def test_not_experimental_and_no_zip_instructions(self):
        t = self.titles(xml=XML.replace("<b>Experimental.</b>", "").replace("Install Plugin from Disk", ""))
        self.assertIn("Experimental でない", t)
        self.assertIn("zip での入れ方が無い", t)

    def test_until_build_added(self):
        self.assertIn("untilBuild", self.titles(gradle=GRADLE.replace("provider { null }", '"263.*"')))

    def test_zip_name_in_publish_changed(self):
        self.assertIn("zip の名前", self.titles(publish="gh release upload foo.zip"))

    def test_gradle_version_not_from_catalog(self):
        self.assertIn("version が katachiIntellij を読んでいない", self.titles(gradle=GRADLE.replace("katachiIntellij", "other")))

    def test_notes_not_in_descending_order(self):
        self.assertIn("新しい順", self.titles(xml=XML.replace("0.6.0 (with katachi 0.6.0)", "0.4.0 (with katachi 0.6.0)")))

    def test_dev_only_files_do_not_count_as_plugin_code(self):
        # preview・テスト・SCREENS.md は zip に入らない。build.gradle.kts は別の行で目視に回す
        joined = " ".join(zc.PLUGIN_CODE)
        self.assertIn("src/main", joined)
        self.assertIn("src/shared", joined)
        for dev in ("src/preview", "src/test", "build.gradle.kts", "SCREENS.md"):
            self.assertNotIn(dev, joined)

    def test_render_has_warn_headings_in_the_report_format(self):
        _, warns = self.run_check(publish="x")
        text = zc.render([(False, "x")], warns)
        self.assertRegex(text, r"(?m)^### \[WARN / priority 8/10\] ")


if __name__ == "__main__":
    unittest.main()

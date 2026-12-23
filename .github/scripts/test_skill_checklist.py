"""katachi skill のチェックリストを読み書きする script（skills/katachi/scripts/checklist.py）のテスト。

配布する skill の中にテストを置かないため、ここに置く。
実行: python3 -m unittest discover -s .github/scripts -p 'test_*.py'
"""
import json
import pathlib
import subprocess
import sys
import tempfile
import unittest

SKILL = pathlib.Path(__file__).resolve().parents[2] / "skills" / "katachi"
SCRIPT = SKILL / "scripts" / "checklist.py"
LANGUAGES = ("en", "ja")


class SkillChecklistTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)

    def page(self, language):
        page = pathlib.Path(self.directory.name) / ("%s.html" % language)
        page.write_bytes((SKILL / "assets" / language / "check-list.html").read_bytes())
        return page

    def run_script(self, page, *arguments, stdin="", ok=True):
        done = subprocess.run(
            [sys.executable, "-B", str(SCRIPT), str(page), *arguments],
            input=stdin, capture_output=True, encoding="utf-8",
        )
        self.assertEqual(done.returncode == 0, ok, done.stdout + done.stderr)
        return done.stdout if ok else done.stderr

    def value(self, page, path):
        return json.loads(self.run_script(page, "show", path))

    def each_page(self):
        return [self.page(language) for language in LANGUAGES]

    def test_merge_changes_only_the_two_blocks(self):
        for page in self.each_page():
            before = page.read_text(encoding="utf-8")
            self.run_script(page, "merge", stdin=json.dumps({"checklist": {"meta": {"version": "0.5.0"}}}))
            after = page.read_text(encoding="utf-8")
            self.assertEqual(self.value(page, "checklist.meta.version"), "0.5.0")
            opening = '<script type="application/json" id="checklist">'
            self.assertEqual(before.split("\n" + opening)[0], after.split("\n" + opening)[0])
            self.assertEqual(before.rsplit("\n</script>", 1)[1], after.rsplit("\n</script>", 1)[1])

    def test_merge_updates_a_role_in_place(self):
        for page in self.each_page():
            role = {"name": "ViewModel", "group": "Feature", "forbidden": ["android"]}
            self.run_script(page, "merge", stdin=json.dumps({"report": {"roles": [role]}}))
            rule = {"text": "android", "by": "ktFileContent", "how": "not.import"}
            role = {"name": "ViewModel", "group": "Feature", "forbidden": [rule]}
            self.run_script(page, "merge", stdin=json.dumps({"report": {"roles": [role]}}))
            self.assertEqual([r["forbidden"] for r in self.value(page, "report.roles")], [[rule]])

    def test_a_closing_script_tag_in_a_text_does_not_end_the_block(self):
        for page in self.each_page():
            text = "a page with </script> and <!-- in it"
            self.run_script(page, "warn", "4", text)
            self.assertIn(text, self.run_script(page, "show"))

    def test_done_and_left(self):
        for page in self.each_page():
            self.assertIn("0-1 is not done", self.run_script(page, "left"))
            self.run_script(page, "done", "0-1", "0-2")
            self.assertNotIn("0-1 is not done", self.run_script(page, "left"))
            self.run_script(page, "undone", "0-1")
            left = self.run_script(page, "left")
            self.assertIn("0-1 is not done", left)
            self.assertNotIn("0-2 is not done", left)

    def test_left_asks_for_naming_only_where_a_name_can_vary(self):
        for page in self.each_page():
            common = {"importance": 1, "group": "Meta"}
            roles = [
                {**common, "name": "ProjectReadme", "layout": "README.md"},
                {**common, "name": "Script", "layout": "scripts/*.sh"},
            ]
            self.run_script(page, "merge", stdin=json.dumps({"report": {"roles": roles}}))
            left = self.run_script(page, "left")
            self.assertNotIn("ProjectReadme has no naming", left)
            self.assertIn("Script has no naming", left)

    def test_left_names_a_role_that_a_merge_added_twice(self):
        for page in self.each_page():
            def merge(name, group, layout):
                role = {"name": name, "group": group, "layout": layout}
                self.run_script(page, "merge", stdin=json.dumps({"report": {"roles": [role]}}))

            merge("ViewModel", "Feature.Ui", "feature/*/*ViewModel.kt")
            merge("UnitTest", "Core", "core/**/*Test.kt")
            merge("UnitTest", "Feature", "feature/**/*Test.kt")
            self.assertNotIn("more than once", self.run_script(page, "left"))
            merge("ViewModel", "Feature", "feature/*/*ViewModel.kt")
            left = self.run_script(page, "left")
            self.assertIn("ViewModel is there more than once (in Feature.Ui, Feature)", left)
            self.assertNotIn("UnitTest is there", left)

    def test_a_mistake_writes_nothing(self):
        for page in self.each_page():
            before = page.read_bytes()
            self.run_script(page, "merge", stdin="{", ok=False)
            self.run_script(page, "merge", stdin=json.dumps({"report": {"role": []}}), ok=False)
            self.run_script(page, "merge", stdin=json.dumps({"checklist": {"meta": {"nope": 1}}}), ok=False)
            said = self.run_script(page, "merge", stdin=json.dumps({"report": {"roles": [{"name": "A", "documented": False}]}}), ok=False)
            self.assertIn("an entry of report.roles has no documented", said)
            self.run_script(page, "done", "9-9", ok=False)
            self.run_script(page, "set", "report.roles", stdin=json.dumps({"report": {"roles": []}}), ok=False)
            self.assertEqual(page.read_bytes(), before)

    def test_done_names_what_the_item_should_have_written(self):
        for page in self.each_page():
            said = self.run_script(page, "done", "0-1", "1-3")
            self.assertIn("still empty where these items write: checklist.preferences (1-3)", said)
            self.run_script(page, "merge", stdin=json.dumps({"checklist": {"preferences": {"oneRolePerFile": "yes"}}}))
            self.assertEqual(self.run_script(page, "done", "1-3"), "written\n")

    def test_broken_json_says_where_it_breaks(self):
        for page in self.each_page():
            message = self.run_script(page, "merge", stdin='{"checklist": {}}, "report": {}}', ok=False)
            self.assertIn('{"checklist": {}} >>> here >>> , "report"', message)
            self.assertIn("one closing bracket too many", message)


if __name__ == "__main__":
    unittest.main()

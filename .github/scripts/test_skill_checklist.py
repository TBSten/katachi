"""katachi skill のチェックリストを読み書きする script（skills/katachi/scripts/checklist.py）のテスト。

配布する skill の中にテストを置かないため、ここに置く。
実行: python3 -m unittest discover -s .github/scripts -p 'test_*.py'
"""
import json
import os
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
            self.assertIn("`done all` marks them", self.run_script(page, "left"))
            self.run_script(page, "done", "0-1", "0-2")
            self.assertNotIn("0-1 is not done", self.run_script(page, "left"))
            self.run_script(page, "undone", "0-1")
            left = self.run_script(page, "left")
            self.assertIn("0-1 is not done", left)
            self.assertNotIn("0-2 is not done", left)

    def test_done_all_marks_the_items_of_steps_0_to_5(self):
        for page in self.each_page():
            self.assertIn("Leave the marks", self.run_script(page, "done", "all"))
            steps = self.value(page, "checklist.steps")
            for step in steps:
                self.assertEqual({item["done"] for item in step["items"]}, {not step.get("optional")}, step["id"])
            self.assertNotIn("is not done", self.run_script(page, "left"))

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

    def test_left_asks_a_rule_on_build_files_for_no_layout(self):
        for page in self.each_page():
            rule = {"name": "BuildScript", "group": "Gradle", "constraintOnly": True, "importance": 4}
            self.run_script(page, "merge", stdin=json.dumps({"report": {"roles": [rule]}}))
            asked = [line for line in self.run_script(page, "left").splitlines() if line.startswith("BuildScript")]
            self.assertEqual(asked, ["BuildScript has no note"])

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

    def definition(self, page, roles):
        """`katachi lint` が検証モジュールに残す定義の JSON を、仮のプロジェクトに置く。"""
        root = pathlib.Path(self.directory.name) / "project"
        path = root / "architecture-test" / "build" / "katachi" / "internalDefinitionJson" / "definition.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps({"schemaVersion": 1, "roles": roles}), encoding="utf-8")
        meta = {"projectRoot": str(root), "moduleDir": "architecture-test"}
        self.run_script(page, "merge", stdin=json.dumps({"checklist": {"meta": meta}}))

    def test_roles_come_from_the_definition(self):
        def role(name, groups, *paths, gradle=False):
            layout = [{"path": "feature", "kind": "Directory", "matchedCount": None}]
            layout += [{"path": path, "kind": "File", "matchedCount": 3} for path in paths]
            return {"name": name, "groupPath": groups, "declaredByGradle": gradle, "layout": layout}

        for page in self.each_page():
            self.definition(page, [
                role("ViewModel", ["Feature", "Ui"], "feature/*/ui/*ViewModel.kt"),
                role("ProjectReadme", [], "README.md"),
                role("BuildScript", ["Gradle"], "build.gradle.kts", gradle=True),
                role("RoleDefinition", ["KatachiDefinition"], "architecture-test/**/*Role.kt"),
            ])
            rule = {"text": "android", "by": "ktFileContent", "how": "not.import"}
            written = [{"name": "ViewModel", "group": "Feature.Ui", "naming": "one class", "forbidden": [rule]}, {"name": "Gone"}]
            self.run_script(page, "merge", stdin=json.dumps({"report": {"roles": written}}))
            self.assertIn("Gone", self.run_script(page, "roles", "ViewModel=5"))
            self.assertEqual(self.value(page, "report.roles"), [
                {
                    "name": "ViewModel", "group": "Feature.Ui", "naming": "one class", "forbidden": [rule],
                    "importance": 5, "layout": "feature/*/ui/*ViewModel.kt", "count": 3,
                },
                {"importance": 3, "name": "ProjectReadme", "group": "(root)", "layout": "README.md", "naming": None, "count": 3},
            ])
            self.assertIn("no Role Nope", self.run_script(page, "roles", "Nope=2", ok=False))

    def test_roles_without_the_definition_say_what_to_run(self):
        page = self.page("en")
        self.assertIn("katachi lint", self.run_script(page, "roles", ok=False))
        self.assertEqual(self.value(page, "report.roles"), [])

    def start(self, root, *arguments, ok=True):
        """`katachi` の代わりに、版と doctor の 1 行だけを返す script を PATH の先頭に置いて start を呼ぶ。"""
        tools = pathlib.Path(self.directory.name) / "tools"
        tools.mkdir(exist_ok=True)
        fake = tools / "katachi"
        fake.write_text("#!/bin/sh\n[ \"$1\" = --version ] && echo 'katachi 0.5.0' || echo 'Kotlin: 2.4.10 (from the catalog)'\n", encoding="utf-8")
        fake.chmod(0o755)
        done = subprocess.run(
            [sys.executable, "-B", str(SCRIPT), "start", *arguments], cwd=root, capture_output=True, encoding="utf-8",
            env={**os.environ, "PATH": "%s%s%s" % (tools, os.pathsep, os.environ["PATH"])},
        )
        self.assertEqual(done.returncode == 0, ok, done.stdout + done.stderr)
        return done.stdout if ok else done.stderr

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_makes_the_page_and_fills_in_what_a_command_can_tell(self):
        root = pathlib.Path(self.directory.name) / "shop"
        (root / "app" / "src").mkdir(parents=True)
        self.assertIn("settings.gradle", self.start(root, "en", ok=False))
        (root / "settings.gradle.kts").write_text('rootProject.name = "shop"\n', encoding="utf-8")
        (root / "app" / "src" / "Main.kt").write_text("fun main() {}\n", encoding="utf-8")
        self.assertIn("en or ja", self.start(root, "fr", ok=False))

        printed = self.start(root, "ja")
        self.assertIn("source files: 1 -> references/setup/small-project.md", printed)
        self.assertIn("app/src/Main.kt", printed)
        page = root / "tmp" / "install-katachi" / "check-list.html"
        self.assertEqual(self.value(page, "checklist.meta.version"), "0.5.0")
        self.assertEqual(self.value(page, "checklist.meta.kotlin"), "2.4.10")
        self.assertEqual(self.value(page, "report.meta.projectName"), "shop")
        left = self.run_script(page, "left")
        self.assertNotIn("0-1", left)
        self.assertNotIn("0-2", left)
        self.assertIn("1-1", left)
        self.assertIn("there already", self.start(root, "ja", ok=False))

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_goes_on_when_git_does_not_let_it_write(self):
        root = pathlib.Path(self.directory.name) / "sandboxed"
        root.mkdir()
        (root / "settings.gradle.kts").write_text('rootProject.name = "sandboxed"\n', encoding="utf-8")
        subprocess.run(["git", "init", "-q"], cwd=root, check=True)
        # sandbox が .git への書き込みを断るのと同じく、書き込みが OSError になる形にする
        exclude = root / ".git" / "info" / "exclude"
        if exclude.exists():
            exclude.unlink()
        exclude.mkdir(parents=True)

        printed = self.start(root, "en")
        self.assertIn("TO DO, with the permission to write into .git: add the line /tmp/install-katachi/", printed)
        self.assertEqual(self.value(root / "tmp" / "install-katachi" / "check-list.html", "checklist.meta.git"), "yes")


if __name__ == "__main__":
    unittest.main()

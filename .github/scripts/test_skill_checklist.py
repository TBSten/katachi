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
        if ok is None:  # 通っても断られてもよい呼び出し
            return done.stdout + done.stderr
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
            self.assertIn('Script has no naming: what its files are called', left)
            self.assertIn('{ "name": "Script", "group": ', left)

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
            self.assertIn("goes into the definition (3-2), not into the page", said)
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
                role("BuildLogic", [], "buildSrc/build.gradle", "buildSrc/src/main/groovy/*.gradle"),
                role("GitIgnore", [], "**/.gitignore"),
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
                {  # 1 行目が決まった名前でも、名前が変わる行があればそこから取る（取らないと left が「naming が無い」と言う）
                    "importance": 3, "name": "BuildLogic", "group": "(root)", "naming": "*", "count": 6,
                    "layout": "buildSrc/build.gradle, buildSrc/src/main/groovy/*.gradle",
                },
                # 名前が拡張子だけのファイル（.gitignore）は、名前そのものを naming にする（空だと left がもう一度求めた）
                {"importance": 3, "name": "GitIgnore", "group": "(root)", "layout": "**/.gitignore", "naming": ".gitignore", "count": 3},
            ])
            self.assertIn("no Role Nope", self.run_script(page, "roles", "Nope=2", ok=False))
            # `set report.roles` で一覧を置き換えて 33 個のうち 4 個だけ残した run があった。left が足りない Role を言う
            self.assertNotIn("report.roles lacks", self.run_script(page, "left"))
            self.run_script(page, "set", "report.roles", stdin=json.dumps([{"name": "ViewModel", "group": "Feature.Ui", "forbidden": [rule]}]))
            self.assertIn("report.roles lacks 3 Role(s) of the definition (ProjectReadme, BuildLogic, GitIgnore): run `roles`", self.run_script(page, "left"))
            self.run_script(page, "roles")
            self.assertNotIn("report.roles lacks", self.run_script(page, "left"))
            self.assertEqual(self.value(page, "report.roles[name=ViewModel].forbidden"), [rule])

    def test_roles_name_the_entry_of_a_rule_on_build_files(self):
        # build ファイルのルールは一覧に出ないので、記録の項目の名前を検査のログから探す run があった
        page = self.page("en")
        layout = [{"path": "build.gradle.kts", "kind": "File", "matchedCount": 3}]
        script = {"name": "BuildScript", "groupPath": ["Gradle"], "declaredByGradle": True, "layout": layout}
        self.definition(page, [{**script, "constraints": [{"name": "a feature does not depend on another feature"}]},
                               {**script, "name": "SettingsScript", "constraints": []}])
        printed = self.run_script(page, "roles")
        self.assertIn('{ "name": "BuildScript", "group": "Gradle", "constraintOnly": true } ("a feature does not depend', printed)
        self.assertNotIn("SettingsScript", printed)

    def test_roles_and_done_all_refuse_a_file_that_holds_two_roles(self):
        # lint の「Files not split」を読んでも分けずに終える run があった（codex の effort 低で 4 本中 2 本）。
        # 締めに必ず通る `roles` と `done all` が止める。oneRolePerFile を no にした利用者には言わない
        def role(name, file, gradle=False, group="Feature"):
            layout = [{"path": "feature/*/%s.kt" % name, "kind": "File", "matchedCount": 1}]
            return {"name": name, "qualifiedName": "%s.%s" % (group, name), "groupPath": [group], "declaredByGradle": gradle,
                    "declaredAt": {"fileName": file, "line": 1}, "layout": layout}

        for page in self.each_page():
            self.definition(page, [
                role("ViewModel", "Roles.kt"), role("UseCase", "Roles.kt"), role("Screen", "ScreenRole.kt"),
                role("BuildScript", "GradleGroup.kt", gradle=True), role("Settings", "GradleGroup.kt", gradle=True),
                role("RoleDefinition", "ProjectArchitecture.kt", group="KatachiDefinition"),
                role("GroupDefinition", "ProjectArchitecture.kt", group="KatachiDefinition"),
            ])
            for command in (("roles",), ("done", "all")):
                refused = self.run_script(page, *command, ok=False)
                self.assertIn("1 file(s) of the definition hold 2 or more Roles or groups: Roles.kt (ViewModel, UseCase)", refused)
                self.assertIn("This is part of the setup, not a question for the user", refused)  # 締めで止められると尋ねて終える run があった
            self.run_script(page, "merge", stdin=json.dumps({"checklist": {"preferences": {"oneRolePerFile": "no"}}}))
            self.assertIn("3 Roles", self.run_script(page, "roles"))

    def test_roles_take_out_the_rules_an_earlier_draft_left_as_words(self):
        for page in self.each_page():
            layout = [{"path": "feature/*/ui/*ViewModel.kt", "kind": "File", "matchedCount": 3}]
            self.definition(page, [{"name": "ViewModel", "groupPath": ["Feature"], "declaredByGradle": False, "layout": layout}])
            self.assertNotIn("earlier draft", self.run_script(page, "roles"))
            checked = {"text": "android", "by": "ktFileContent", "how": "not.import"}
            draft = [
                {"name": "ViewModel", "group": "Feature", "allowed": ["calls use cases"], "forbidden": [checked, "another feature"]},
                {"name": "BuildFile", "group": "Gradle", "constraintOnly": True, "importance": 4, "note": "x", "forbidden": ["another feature"]},
                {"name": "BuildScript", "group": "Gradle", "constraintOnly": True, "importance": 4, "note": "x", "forbidden": [checked]},
            ]
            self.run_script(page, "merge", stdin=json.dumps({"report": {"roles": draft}}))
            # 前のセッションが言葉のまま残したルールは、定義から書き直す段階で外す（left で初めて知って set で書き直すと、
            # Role の layout まで消えた）。by のあるルールと、それを持つ constraintOnly の項目は残す
            self.assertIn("ViewModel (2), BuildFile (1, the whole entry", self.run_script(page, "roles"))
            roles = {role["name"]: role for role in self.value(page, "report.roles")}
            self.assertEqual(sorted(roles), ["BuildScript", "ViewModel"])
            self.assertEqual((roles["ViewModel"]["allowed"], roles["ViewModel"]["forbidden"]), ([], [checked]))
            self.assertNotIn("do not say how they are checked", self.run_script(page, "left"))

    def test_left_says_when_no_role_has_a_rule(self):
        for page in self.each_page():
            role = {"importance": 3, "name": "ViewModel", "group": "Feature", "layout": "feature/*/ui/*ViewModel.kt", "naming": "one class"}
            self.run_script(page, "merge", stdin=json.dumps({"report": {"roles": [role]}}))
            self.assertIn("no Role has a rule", self.run_script(page, "left"))
            rule = {"text": "android", "by": "ktFileContent", "how": "not.import"}
            self.run_script(page, "merge", stdin=json.dumps({"report": {"roles": [{**role, "forbidden": [rule]}]}}))
            self.assertNotIn("no Role has a rule", self.run_script(page, "left"))

    def test_left_asks_for_no_constraint_where_the_setup_has_no_konsist(self):
        # Konsist を入れない導入で「制約を書け」と言われ、書けない制約を 2 回書こうとした run があった
        page = self.page("en")
        root = pathlib.Path(self.directory.name) / "project"
        (root / "architecture-test").mkdir(parents=True)
        build = root / "architecture-test" / "build.gradle.kts"
        role = {"importance": 3, "name": "ViewModel", "group": "Feature", "layout": "feature/*/ui/*ViewModel.kt", "naming": "one class"}
        meta = {"projectRoot": str(root), "moduleDir": "architecture-test"}
        self.run_script(page, "merge", stdin=json.dumps({"checklist": {"meta": meta}, "report": {"roles": [role]}}))
        build.write_text('dependencies { testImplementation("me.tbsten.katachi:katachi-core:0.5.0") }', encoding="utf-8")
        self.assertIn("this setup has no Konsist", self.run_script(page, "left"))
        build.write_text("dependencies { testImplementation(libs.katachi.konsist) }", encoding="utf-8")
        self.assertIn("write the constraints", self.run_script(page, "left"))

    def test_roles_without_the_definition_say_what_to_run(self):
        page = self.page("en")
        self.assertIn("katachi lint", self.run_script(page, "roles", ok=False))
        self.assertEqual(self.value(page, "report.roles"), [])

    def test_roles_and_done_all_refuse_a_role_that_takes_several_packages(self):
        # 実プロジェクトで、haiku の 5 本とも module を `"**" / "*".ktFile()` の 1 行で受ける定義を書き、検査は通った。
        # 違う package に置いたファイルも通るので、締めに必ず通る `roles` と `done all` が止める。
        # `**` の下が 1 ディレクトリだけ・名前の形・test の source set・build の Role・定義の Role には言わない
        def role(name, *paths, gradle=False, group="Library"):
            layout = [{"path": "core", "kind": "Directory", "matchedCount": None}]
            layout += [{"path": path, "kind": "File", "matchedCount": 3} for path in paths]
            return {"name": name, "qualifiedName": "%s.%s" % (group, name), "groupPath": [group], "declaredByGradle": gradle,
                    "declaredAt": {"fileName": name + "Role.kt", "line": 1}, "layout": layout}

        fine = [
            role("Rule", "rules/src/main/kotlin/com/example/rules/**/*Rule.kt"),
            role("Api", "core/src/main/kotlin/com/example/core/api/**/*.kt"),
            role("UnitTest", "**/src/test/kotlin/**/*.kt", "core/src/commonTest/kotlin/**/*.kt"),
            role("Docs", "docs/**/*", "docs/**/*.md"),
            role("BuildScript", "**/*.kts", gradle=True, group="Gradle"),
            role("RoleDefinition", "architecture-test/**/*.kt", group="KatachiDefinition"),
        ]
        for page in self.each_page():
            self.definition(page, fine)
            root = pathlib.Path(self.directory.name) / "project"
            for name in ("api/Rule.kt", "api/editorconfig/IndentStyle.kt", "internal/RuleRunner.kt", "internal/filter/RuleFilter.kt", "ast/Node.kt"):
                (root / "core/src/main/kotlin/com/example/core" / name).parent.mkdir(parents=True, exist_ok=True)
                (root / "core/src/main/kotlin/com/example/core" / name).write_text("", encoding="utf-8")
            for name in ("rules/src/main/kotlin/com/example/rules/a/NoTabsRule.kt", "rules/src/main/kotlin/com/example/rules/b/IndentRule.kt",
                         "rules/src/test/kotlin/com/example/rules/a/NoTabsRuleTest.kt", "rules/src/test/kotlin/com/example/rules/b/IndentRuleTest.kt"):
                (root / name).parent.mkdir(parents=True, exist_ok=True)
                (root / name).write_text("", encoding="utf-8")
            self.assertIn("4 Roles", self.run_script(page, "roles"))
            # 制約を付けても、共通の package を `**` の前に書いても止める（止められた run が、そのどちらかで layout の広さを保った）
            self.definition(page, fine + [
                role("Cli", "cli/**/*.kt"), {**role("Legacy", "legacy/src/main/java/**/*.java"), "constraints": [{"name": "a source file of legacy"}]},
                role("Core", "core/src/main/kotlin/com/example/core/**/*.kt"),
            ])
            for command in (("roles",), ("done", "all")):
                refused = self.run_script(page, *command, ok=False)
                self.assertIn("3 Role(s) take every file of several packages at once: Cli (cli/**/*.kt); Legacy (legacy/src/main/java/**/*.java); "
                              "Core (core/src/main/kotlin/com/example/core/**/*.kt: api, ast, internal). ", refused)
                self.assertIn("This is part of the setup, not a question for the user", refused)

    def start(self, root, *arguments, ok=True, kotlin="2.4.10"):
        """`katachi` の代わりに、版と doctor の 1 行だけを返す script を PATH の先頭に置いて start を呼ぶ。"""
        tools = pathlib.Path(self.directory.name) / "tools"
        tools.mkdir(exist_ok=True)
        fake = tools / "katachi"
        fake.write_text("#!/bin/sh\n[ \"$1\" = --version ] && echo 'katachi 0.5.0' || echo 'Kotlin: %s (from the catalog)'\n" % kotlin, encoding="utf-8")
        fake.chmod(0o755)
        done = subprocess.run(
            [sys.executable, "-B", str(SCRIPT), "start", *arguments], cwd=root, capture_output=True, encoding="utf-8",
            env={**os.environ, "PATH": "%s%s%s" % (tools, os.pathsep, os.environ["PATH"])},
        )
        self.assertEqual(done.returncode == 0, ok, done.stdout + done.stderr)
        return done.stdout if ok else done.stderr

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_cuts_a_long_directory_only_in_a_big_project(self):
        # ファイルの一覧は呼び出しのたびに送り直される。300 ファイル以上のプロジェクトでは、道を 1 度だけ書く木の形にし、
        # 長いディレクトリを「終わりの同じ名前は 1 つの形と数」「残りは先頭の 8 個」に縮める。形に合わない 1 個（helpers.kt）は残す
        for name, count in (("small", 40), ("big", 320)):
            root = pathlib.Path(self.directory.name) / name
            (root / "app" / "dto").mkdir(parents=True)
            (root / "app" / "model").mkdir()
            (root / "settings.gradle.kts").write_text('rootProject.name = "%s"\n' % name, encoding="utf-8")
            (root / ".gitignore").write_text(".kotlin\n.local\n", encoding="utf-8")
            for index in range(count):
                (root / "app" / "dto" / ("Order%dDto.kt" % index)).write_text("", encoding="utf-8")
            for word in ("Alert", "Badge", "Hiker", "Photo", "Region", "Review", "Route", "Season", "Trail", "Waypoint", "Weather", "Zone", "Yard"):
                (root / "app" / "model" / (word + ".kt")).write_text("", encoding="utf-8")
            (root / "app" / "dto" / "helpers.kt").write_text("", encoding="utf-8")
            subprocess.run(["git", "init", "-q"], cwd=root, check=True)
            subprocess.run(["git", "add", "-A"], cwd=root, check=True)
            printed = self.start(root, "en")
            if name == "small":
                self.assertIn("Order39Dto.kt", printed)
                self.assertIn("Zone.kt", printed)
                self.assertNotIn("a long directory is cut", printed)
            else:
                lines = printed.splitlines()
                self.assertIn("app/", lines)
                self.assertIn("  dto/: *Dto.kt x320 (Order0Dto.kt Order100Dto.kt ...) helpers.kt", lines)
                self.assertIn("  model/: Alert.kt Badge.kt Hiker.kt Photo.kt Region.kt Review.kt Route.kt Season.kt (+5)", lines)
                self.assertIn("a long directory is cut", printed)
                self.assertIn("an indented line is below the directory above it", printed)
                self.assertNotIn("Order319Dto.kt", printed)

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_prints_a_small_project_as_a_tree_where_that_is_shorter(self):
        # 300 ファイル未満でも、module ごとに長い package の道が繰り返す形は木の方が 1 KB 以上短い（211 ファイルの題材で 12.8 → 10.2 KB）
        root = pathlib.Path(self.directory.name) / "modules"
        features = ("address", "banner", "brand", "campaign", "cart", "catalog", "coupon", "order", "profile", "review",
                    "search", "seller", "shipping", "stock", "store", "wish")
        for feature in features:
            for layer, name in (("domain", "Get%sUseCase"), ("ui", "%sViewModel"), ("ui", "%sUiState"), ("data", "%sRepository")):
                directory = root / "feature" / feature / "src" / "main" / "kotlin" / "com" / "example" / "shop" / "feature" / feature / layer
                directory.mkdir(parents=True, exist_ok=True)
                (directory / ((name % feature.title()) + ".kt")).write_text("", encoding="utf-8")
            (root / "feature" / feature / "build.gradle.kts").write_text("", encoding="utf-8")
        (root / "settings.gradle.kts").write_text('rootProject.name = "modules"\n', encoding="utf-8")
        (root / ".gitignore").write_text(".kotlin\n.local\n", encoding="utf-8")
        subprocess.run(["git", "init", "-q"], cwd=root, check=True)
        subprocess.run(["git", "add", "-A"], cwd=root, check=True)
        printed = self.start(root, "en")
        lines = printed.splitlines()
        self.assertIn("  cart/: build.gradle.kts", lines)
        self.assertIn("    src/main/kotlin/com/example/shop/feature/cart/", lines)
        self.assertIn("      ui/: CartUiState.kt CartViewModel.kt", lines)
        self.assertIn("an indented line is below the directory above it", printed)
        self.assertNotIn("a long directory is cut", printed)

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_prints_a_long_list_as_a_tree(self):
        # 実プロジェクト（ソース 451 ファイル）は名前が繰り返さないので何も縮まらず、一覧が 60.9 KB になった。
        # 木の形は道を 1 度だけ書き、ソースが 1 つも無いディレクトリは 1 行にする。16 KB を超えたら、もう一段縮める
        root = pathlib.Path(self.directory.name) / "wide"
        words = ("Alert", "Badge", "Hiker", "Photo", "Region", "Review")
        for module in range(30):
            for layer in ("data", "domain", "ui", "internal/mapper"):
                directory = root / ("module%02d" % module) / "src" / "main" / "kotlin" / "com" / "example" / "outdoors" / "application" / ("module%02d" % module) / layer
                directory.mkdir(parents=True)
                for word in words:
                    (directory / ("%s%02d%s.kt" % (word, module, layer[:2].title()))).write_text("", encoding="utf-8")
        for chapter in range(8):
            (root / "docs" / "guide" / ("chapter%d" % chapter)).mkdir(parents=True)
            for page in range(5):
                (root / "docs" / "guide" / ("chapter%d" % chapter) / ("page%d.md" % page)).write_text("", encoding="utf-8")
        (root / "docs" / "guide" / "chapter0" / "how to write a page .pdf").write_text("", encoding="utf-8")  # 空白のある名前
        (root / "module00" / "release notes.txt").write_text("", encoding="utf-8")
        (root / ".github" / "workflows").mkdir(parents=True)
        (root / ".github" / "workflows" / "ci.yml").write_text("", encoding="utf-8")
        (root / "settings.gradle.kts").write_text('rootProject.name = "wide"\n', encoding="utf-8")
        (root / ".gitignore").write_text(".kotlin\n.local\n", encoding="utf-8")
        subprocess.run(["git", "init", "-q"], cwd=root, check=True)
        subprocess.run(["git", "add", "-A"], cwd=root, check=True)
        printed = self.start(root, "en")
        lines = printed.splitlines()
        self.assertIn("docs/**: 41 files, no source (.md x40 .pdf x1)", lines)
        self.assertIn(".github/workflows/: ci.yml", lines)  # 小さいものは名前を出す（Role は名前で書くので、自分で一覧を取りに行かせない）
        self.assertIn('module00/: "release notes.txt"', lines)  # 空白のある名前が 2 つあるだけで、全部を 1 行ずつ出していた
        self.assertIn("a name with a space in it is in quotes", printed)
        self.assertIn("module07/src/main/kotlin/com/example/outdoors/application/module07/", lines)  # 子が 1 つの道は 1 行にまとめる
        self.assertIn("  data/: Alert07Da.kt Badge07Da.kt Hiker07Da.kt Photo07Da.kt Region07Da.kt Review07Da.kt", lines)
        self.assertIn("  internal/mapper/: Alert07In.kt Badge07In.kt Hiker07In.kt Photo07In.kt Region07In.kt Review07In.kt", lines)
        self.assertIn("an indented line is below the directory above it", printed)
        self.assertEqual(printed.count("com/example/outdoors"), 30)  # 行ごとに繰り返すと 120 回
        listed = printed[printed.index("tracked files: "):]
        self.assertLess(len(listed.encode("utf-8")), 16000)

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_makes_the_page_and_fills_in_what_a_command_can_tell(self):
        root = pathlib.Path(self.directory.name) / "shop"
        (root / "app" / "src").mkdir(parents=True)
        self.assertIn("settings.gradle", self.start(root, "en", ok=False))
        (root / "settings.gradle.kts").write_text('rootProject.name = "shop"\n', encoding="utf-8")
        (root / "app" / "src" / "Main.kt").write_text("fun main() {}\n", encoding="utf-8")
        self.assertIn("en or ja", self.start(root, "fr", ok=False))

        printed = self.start(root, "ja")
        # 読むページは出力の最後の行（一覧のあとに探させない）。一覧はディレクトリごとに 1 行
        self.assertEqual(printed.strip().splitlines()[-1], "source files: 1 -> references/setup/small-project.md")
        # 長い出力を head で切る agent にも読むページが伝わるよう、最初の行にも出す
        self.assertEqual(printed.strip().splitlines()[0], "source files: 1 -> references/setup/small-project.md")
        self.assertIn("app/src/: Main.kt", printed)
        page = root / "tmp" / "install-katachi" / "check-list.html"
        self.assertEqual(self.value(page, "checklist.meta.version"), "0.5.0")
        self.assertEqual(self.value(page, "checklist.meta.kotlin"), "2.4.10")
        self.assertEqual(self.value(page, "report.meta.projectName"), "shop")
        # 小さいプロジェクトでは、長い手順の言葉で書かれた項目を 1 つずつ並べない（並べると、小さいモデルが
        # 「やっていない作業」と読んで印を付けず、未完了と報告した）
        self.assertEqual(self.value(page, "checklist.meta.route"), "setup/small-project.md")
        # 1 枚の道がやらない作業（空の定義での実行・リファクタリング前のログ）を、ページの項目が言わない
        labels = {item["id"]: item["label"] for step in self.value(page, "checklist.steps") for item in step["items"]}
        self.assertNotIn("2-2", labels)
        self.assertNotIn("3-1", labels)
        self.assertEqual(labels["3-2"], "architecture { } 定義（ファイルの置き場所）を書いた")
        self.assertIn("4-1", labels)
        self.assertIn("not marked one by one", self.run_script(page, "done", "1-1"))  # 1 つずつ印を付けたら done all を案内する
        self.run_script(page, "undone", "1-1")
        left = self.run_script(page, "left")
        self.assertIn("items of the page are not marked", left)
        self.assertIn("`done all` marks them", left)
        self.assertNotIn("is not done", left)
        # Role の記録が空のまま `done all` を打っても印を付けない（「every item is marked」で終える run があった）
        self.assertIn("nothing was marked", self.run_script(page, "done", "all", ok=False))
        self.assertIn("items of the page are not marked", self.run_script(page, "left"))

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_where_katachi_is_set_up_makes_nothing_and_names_the_other_pages(self):
        root = pathlib.Path(self.directory.name) / "installed"
        (root / "architecture-test").mkdir(parents=True)
        (root / "settings.gradle.kts").write_text('rootProject.name = "installed"\n', encoding="utf-8")
        (root / "architecture-test" / "build.gradle.kts").write_text("plugins { alias(libs.plugins.katachi) }\n", encoding="utf-8")

        refused = self.start(root, "en", ok=False)
        self.assertIn("set up here already (architecture-test/build.gradle.kts", refused)
        self.assertIn("references/add-and-update/README.md", refused)
        self.assertFalse((root / "tmp").exists())
        # 導入そのものが終わっていないとき（作業用ディレクトリを消した・別の機械で続ける）は、--again で作る
        self.assertIn("references/setup/small-project.md", self.start(root, "en", "--again"))
        self.assertTrue((root / "tmp" / "install-katachi" / "check-list.html").is_file())

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_on_a_setup_that_stopped_names_the_page_to_go_on_with(self):
        root = pathlib.Path(self.directory.name) / "stopped"
        (root / "app" / "src").mkdir(parents=True)
        (root / "settings.gradle.kts").write_text('rootProject.name = "stopped"\n', encoding="utf-8")
        (root / "app" / "src" / "Main.kt").write_text("fun main() {}\n", encoding="utf-8")
        self.start(root, "ja")
        page = root / "tmp" / "install-katachi" / "check-list.html"
        self.run_script(page, "set", "checklist.meta.route", stdin="null")  # 前の版の script が作ったページ
        self.run_script(page, "done", "1-1")

        printed = self.start(root, "en")
        self.assertIn("there already", printed)
        self.assertIn("read references/setup/small-project.md and no step page", printed)
        self.assertNotIn("1-2", printed)  # 項目の番号は手順のページの名前なので、出すとそのページを開きに行く
        self.assertEqual(self.value(page, "checklist.meta.route"), "setup/small-project.md")
        self.assertTrue(self.value(page, "checklist.steps")[1]["items"][0]["done"], "start は進んだ分を消さない")

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_beside_the_page_of_a_finished_setup_names_the_other_pages(self):
        root = pathlib.Path(self.directory.name) / "finished"
        (root / "app" / "src").mkdir(parents=True)
        (root / "settings.gradle.kts").write_text('rootProject.name = "finished"\n', encoding="utf-8")
        (root / "app" / "src" / "Main.kt").write_text("fun main() {}\n", encoding="utf-8")
        self.start(root, "en")
        page = root / "tmp" / "install-katachi" / "check-list.html"
        rule = {"text": "android", "by": "ktFileContent", "how": "not.import"}
        role = {"importance": 3, "name": "Main", "group": "App", "layout": "app/src/*.kt", "naming": "any", "forbidden": [rule]}
        self.run_script(page, "merge", stdin=json.dumps({"report": {"roles": [role], "modules": [{"path": "app"}]}}))
        for line in self.run_script(page, "left").splitlines():  # 空の欄を埋める（導入が書く中身はここでは見ない）
            if line.endswith(" is empty"):
                path = line.split()[0]
                if "takes an array" in self.run_script(page, "set", path, stdin='"x"', ok=None):
                    self.run_script(page, "set", path, stdin='["x"]')
        self.run_script(page, "done", "all")
        self.assertEqual(self.run_script(page, "left").strip(), "nothing is left")

        printed = self.start(root, "en")
        self.assertIn("the page of a finished setup", printed)
        self.assertIn("references/add-and-update/README.md", printed)
        self.assertNotIn("small-project.md", printed)

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_imports_adds_the_header_and_the_imports_a_file_lacks(self):
        root = pathlib.Path(self.directory.name) / "imports"
        root.mkdir()
        (root / "settings.gradle.kts").write_text('rootProject.name = "imports"\n', encoding="utf-8")
        self.start(root, "en")
        page = root / "tmp" / "install-katachi" / "check-list.html"
        self.assertIn("no ProjectArchitecture.kt", self.run_script(page, "imports", ok=False))

        definition = root / "architecture-test" / "src" / "test" / "kotlin" / "com" / "example" / "test" / "architecture"
        (definition / "feature" / "ui").mkdir(parents=True)
        entry = "package com.example.test.architecture\n\nimport me.tbsten.katachi.dsl.architecture\n\n"
        # scaffold が書いた空の定義には何も足さない（先に足すと、あとから書いた header と重なってコンパイルが止まった）
        (definition / "ProjectArchitecture.kt").write_text(entry + "val projectArchitecture = architecture { }\n", encoding="utf-8")
        self.assertIn("still the empty one", self.run_script(page, "imports"))
        self.assertEqual((definition / "ProjectArchitecture.kt").read_text(encoding="utf-8"), entry + "val projectArchitecture = architecture { }\n")
        (definition / "ProjectArchitecture.kt").write_text(entry + "val projectArchitecture = architecture {\n  featureGroup()\n}\n", encoding="utf-8")
        whole = (
            "@file:OptIn(ExperimentalKatachiApi::class)\n\npackage com.example.test.architecture.feature\n\n"
            "import com.example.test.architecture.feature.ui.viewModel\nimport me.tbsten.katachi.ExperimentalKatachiApi\n"
            "import me.tbsten.katachi.dsl.*\nimport me.tbsten.katachi.dsl.gradle.*\nimport me.tbsten.katachi.dsl.kotlin.*\n"
            "import me.tbsten.katachi.konsist.declarations.ktFileContent\n\n"
            'fun DeclarationContainerScope.featureGroup() = "Feature".group {\n  viewModel()\n}\n'
        )
        (definition / "feature" / "FeatureGroup.kt").write_text(whole, encoding="utf-8")
        role = (
            "package com.example.test.architecture.feature.ui\n\nimport me.tbsten.katachi.dsl.*\n\n"
            'fun DeclarationContainerScope.viewModel() = "ViewModel".role {\n  summary = "calls featureGroup (never)"\n  layout { "app" / "*ViewModel".ktFile() }\n  content()\n}\n\n'
            'private fun RoleScope.content() = "rule".ktFileContent {\n  // import of nothing\n}\n'
        )
        (definition / "feature" / "ui" / "ViewModelRole.kt").write_text(role, encoding="utf-8")
        (definition / "ProjectArchitectureTest.kt").write_text("package com.example.test.architecture\n", encoding="utf-8")

        printed = self.run_script(page, "imports")
        # 足すのは使っているものだけ。出力は足したものごとに 1 行で、どのファイルに足したかを言う
        self.assertEqual(printed.splitlines(), [
            "added @file:OptIn(ExperimentalKatachiApi::class): ProjectArchitecture.kt ViewModelRole.kt",
            "added import me.tbsten.katachi.ExperimentalKatachiApi: ProjectArchitecture.kt ViewModelRole.kt",
            "added import com.example.test.architecture.feature.featureGroup: ProjectArchitecture.kt",
            "added import me.tbsten.katachi.dsl.Architecture: ProjectArchitecture.kt",
            "added `: Architecture` to `val projectArchitecture`: ProjectArchitecture.kt",
            "added import me.tbsten.katachi.dsl.kotlin.*: ViewModelRole.kt",
            "added import me.tbsten.katachi.konsist.declarations.ktFileContent: ViewModelRole.kt",
        ])
        self.assertEqual((definition / "feature" / "FeatureGroup.kt").read_text(encoding="utf-8"), whole)
        written = (definition / "ProjectArchitecture.kt").read_text(encoding="utf-8")
        self.assertTrue(written.startswith("@file:OptIn(ExperimentalKatachiApi::class)\n\npackage com.example.test.architecture\n"))
        self.assertIn(
            "import me.tbsten.katachi.dsl.architecture\nimport me.tbsten.katachi.ExperimentalKatachiApi\n"
            "import com.example.test.architecture.feature.featureGroup\nimport me.tbsten.katachi.dsl.Architecture\n\n"
            "val projectArchitecture: Architecture = architecture {", written,
        )
        written = (definition / "feature" / "ui" / "ViewModelRole.kt").read_text(encoding="utf-8")
        self.assertIn(
            "import me.tbsten.katachi.dsl.kotlin.*\nimport me.tbsten.katachi.konsist.declarations.ktFileContent\n\n"
            "fun DeclarationContainerScope.viewModel()", written,
        )
        self.assertNotIn("dsl.gradle", written)  # gradle() を呼ばないファイルには足さない
        self.assertNotIn("feature.ui.content", written)  # 自分のファイルの関数は import しない
        self.assertEqual((definition / "ProjectArchitectureTest.kt").read_text(encoding="utf-8"), "package com.example.test.architecture\n")
        self.assertIn("every file of the definition has its header", self.run_script(page, "imports"))  # 2 回目は何も足さない
        # 入口のファイルに Role を直接書いたら、そこにも DSL の import が要る（summary は拡張プロパティ）
        inline = (definition / "ProjectArchitecture.kt").read_text(encoding="utf-8").replace(
            "  featureGroup()\n", '  featureGroup()\n  "Readme".role {\n    summary = "The README"\n  }\n',
        )
        (definition / "ProjectArchitecture.kt").write_text(inline, encoding="utf-8")
        self.assertEqual(self.run_script(page, "imports").strip(), "added import me.tbsten.katachi.dsl.*: ProjectArchitecture.kt")
        # package の行より上に何が何行あっても、import は package の下に足す（複数行の OptIn でコマンドが止まっていた）
        (definition / "feature" / "UiStateRole.kt").write_text(
            "// the state of a screen\n@file:OptIn(\n    ExperimentalKatachiApi::class,\n)\n\npackage com.example.test.architecture.feature\n\n"
            "import me.tbsten.katachi.ExperimentalKatachiApi\n\n"
            'fun DeclarationContainerScope.uiState() = "UiState".role {\n  layout { "app" / "*UiState".ktFile() }\n}\n', encoding="utf-8",
        )
        self.assertIn("added import me.tbsten.katachi.dsl.*: UiStateRole.kt", self.run_script(page, "imports"))
        self.assertIn(
            "package com.example.test.architecture.feature\n\nimport me.tbsten.katachi.ExperimentalKatachiApi\n"
            "import me.tbsten.katachi.dsl.*\nimport me.tbsten.katachi.dsl.kotlin.*\n\nfun DeclarationContainerScope.uiState()",
            (definition / "feature" / "UiStateRole.kt").read_text(encoding="utf-8"),
        )
        # 引用符の中に呼び出しを書く間違い（`"*.ktFile()"`: コンパイルは通り、何にも合わない）は、ここで直す。
        # 20 本に 3 本が書き、最初の検査で 91 件の違反になった。`"*.yaml".file()` は正しいので触らない
        wrong = (
            "@file:OptIn(ExperimentalKatachiApi::class)\n\npackage com.example.test.architecture.feature\n\n"
            "import me.tbsten.katachi.ExperimentalKatachiApi\nimport me.tbsten.katachi.dsl.*\n\n"
            'fun DeclarationContainerScope.mapper() = "Mapper".role {\n'
            '  layout { "app" / "*Mapper.ktFile()"; "app" / "Main.kt".ktFile(); "deploy" / "*.yaml".file(); "app" / "*.kt".file() }\n}\n'
        )
        (definition / "feature" / "MapperRole.kt").write_text(wrong, encoding="utf-8")
        self.assertEqual(self.run_script(page, "imports").splitlines(), [
            "added import me.tbsten.katachi.dsl.kotlin.*: MapperRole.kt",
            'added nothing, but moved a call out of the quotes (`"*".ktFile()`, not `"*.ktFile()"` or `"Main.kt".ktFile()`): MapperRole.kt',
        ])
        self.assertIn(
            'layout { "app" / "*Mapper".ktFile(); "app" / "Main".ktFile(); "deploy" / "*.yaml".file(); "app" / "*.kt".file() }',
            (definition / "feature" / "MapperRole.kt").read_text(encoding="utf-8"),
        )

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

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_says_when_the_kotlin_directory_is_not_ignored(self):
        # Gradle が最初の実行で作る .kotlin は、.gitignore に無いときだけ定義で ignore() する。その場面でだけ言う
        for name, ignored in (("without", ""), ("with", ".kotlin\n")):
            root = pathlib.Path(self.directory.name) / name
            root.mkdir()
            (root / "settings.gradle.kts").write_text('rootProject.name = "%s"\n' % name, encoding="utf-8")
            (root / ".gitignore").write_text(ignored, encoding="utf-8")
            subprocess.run(["git", "init", "-q"], cwd=root, check=True)
            self.assertEqual('`".kotlin".ignore()`' in self.start(root, "en"), not ignored)

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_names_the_page_of_a_kotlin_that_is_too_old_first_and_last(self):
        # doctor の警告だけでは、止まり方を探して skill 全体を grep し、手順のページを開いていた
        for version, old in (("1.9.25", True), ("2.1.20", True), ("2.2.0", False), ("2.4.10", False)):
            root = pathlib.Path(self.directory.name) / ("kotlin-" + version)
            root.mkdir()
            (root / "settings.gradle.kts").write_text('rootProject.name = "shop"\n', encoding="utf-8")
            subprocess.run(["git", "init", "-q"], cwd=root, check=True)
            lines = self.start(root, "en", kotlin=version).strip().splitlines()
            routes = [line for line in lines if "-> references/setup/small-project.md" in line]
            self.assertEqual(len(routes), 2, lines)
            self.assertEqual(routes[1], lines[-1])
            for line in routes:
                self.assertEqual("references/setup/when-kotlin-is-too-old.md, before any other page" in line, old, line)

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_start_outside_git_says_which_directories_the_definition_leaves_out(self):
        # git が無いと .gitignore が使われず、.gradle・.kotlin・作業ディレクトリが [UnexpectedDirectory] になる
        root = pathlib.Path(self.directory.name) / "plain"
        root.mkdir()
        (root / "settings.gradle.kts").write_text('rootProject.name = "plain"\n', encoding="utf-8")
        (root / ".gitignore").write_text(".gradle/\n.kotlin/\n", encoding="utf-8")
        printed = self.start(root, "en")
        self.assertIn("`.gitignore` does nothing here: `.gradle`, `.kotlin` and `tmp`", printed)
        self.assertEqual(self.value(root / "tmp" / "install-katachi" / "check-list.html", "checklist.meta.git"), "no")
        # git が無いプロジェクトで、埋めようのない gitRoot を「残り」に数えない
        self.assertNotIn("gitRoot", self.run_script(root / "tmp" / "install-katachi" / "check-list.html", "left"))

    @unittest.skipIf(os.name == "nt", "the stand-in for the katachi command is a shell script")
    def test_imports_adds_the_import_of_katachi_definition(self):
        root = pathlib.Path(self.directory.name) / "own"
        root.mkdir()
        (root / "settings.gradle.kts").write_text('rootProject.name = "own"\n', encoding="utf-8")
        self.start(root, "en")
        page = root / "tmp" / "install-katachi" / "check-list.html"
        definition = root / "architecture-test" / "src" / "test" / "kotlin" / "com" / "example" / "test" / "architecture"
        definition.mkdir(parents=True)
        # 例の import を書き落とした run が、検査を 1 回まるごと失っていた（header の 5 つとは別の package にある）
        (definition / "ProjectArchitecture.kt").write_text(
            "@file:OptIn(ExperimentalKatachiApi::class)\n\npackage com.example.test.architecture\n\n"
            "import me.tbsten.katachi.ExperimentalKatachiApi\nimport me.tbsten.katachi.dsl.*\n\n"
            'val projectArchitecture: Architecture = architecture {\n  katachiDefinition(rootPackage = "com.example.test.architecture")\n}\n',
            encoding="utf-8",
        )
        self.assertEqual(
            self.run_script(page, "imports").strip(),
            "added import me.tbsten.katachi.konsist.katachi.katachiDefinition: ProjectArchitecture.kt",
        )
        self.assertIn("every file of the definition has its header", self.run_script(page, "imports"))

    def test_imports_refuses_a_package_of_the_definition_that_git_ignores(self):
        # 定義のパッケージを build と名付けると .gitignore の build/ に掛かり、手元では通るのにコミットされない
        root = pathlib.Path(self.directory.name) / "ignored"
        root.mkdir()
        (root / "settings.gradle.kts").write_text('rootProject.name = "ignored"\n', encoding="utf-8")
        (root / ".gitignore").write_text("build/\ntmp/\n", encoding="utf-8")
        subprocess.run(["git", "init", "-q"], cwd=root, check=True)
        self.start(root, "en")
        page = root / "tmp" / "install-katachi" / "check-list.html"
        definition = root / "architecture-test" / "src" / "test" / "kotlin" / "com" / "example" / "test" / "architecture"
        (definition / "build").mkdir(parents=True)
        header = "package com.example.test.architecture%s\n\nimport me.tbsten.katachi.dsl.*\n\n"
        (definition / "ProjectArchitecture.kt").write_text(
            "@file:OptIn(ExperimentalKatachiApi::class)\n\n" + header % "" + "import me.tbsten.katachi.ExperimentalKatachiApi\n"
            "import com.example.test.architecture.build.buildGroup\n\nval projectArchitecture = architecture {\n  buildGroup()\n}\n", encoding="utf-8")
        group = "@file:OptIn(ExperimentalKatachiApi::class)\n\n" + header % ".build" + "import me.tbsten.katachi.ExperimentalKatachiApi\n\nfun ArchitectureScope.buildGroup() = \"Build\".group { }\n"
        (definition / "build" / "BuildGroup.kt").write_text(group, encoding="utf-8")
        refused = self.run_script(page, "imports", ok=False)
        self.assertIn("git ignores files of the definition", refused)
        self.assertIn("the directory build)", refused)
        # imports のあとに書かれたパッケージも、締めの `roles` と `done all` が止める
        for command in (("roles",), ("done", "all")):
            self.assertIn("git ignores files of the definition", self.run_script(page, *command, ok=False))
        (definition / "build").rename(definition / "buildfiles")
        self.assertNotIn("git ignores", self.run_script(page, "imports", ok=None))


if __name__ == "__main__":
    unittest.main()

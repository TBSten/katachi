#!/usr/bin/env python3
"""pr.py のテスト。リポジトリの直下で: python3 -m unittest discover -s .github/scripts -p 'test_*.py'"""
import copy
import json
import math
import os
import re
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parent))
import pr as P  # noqa: E402

REPO = "TBSten/katachi"
URL = "https://app.notion.com/p/" + "a" * 32


def valid() -> dict:
    return {
        "title": "KATACHI-12: hoge を足す",
        "tickets": [
            {"id": "KATACHI-12", "url": URL},
            {"id": "KATACHI-3", "url": URL, "handled": False, "note": "背景の調査"},
        ],
        "impact": {
            "main": [
                {"component": "CLI", "kind": "new", "where": "`katachi hoge`", "what": "hoge する"},
                {"component": "konsist", "kind": "update", "breaking": True, "where": "ktFileContent",
                 "what": "enum の項目が deny by default に", "before": "allow(a | b)", "after": "allow(a) { }",
                 "highlight": True},
                {"component": "script", "kind": "fix", "where": "`hoge { }`", "what": "直した"},
            ],
            "minor": [],
        },
        "verification": ["CLI: `HogeSpec` 3 件（手元）"],
        "userFacingChanges": {"summary": "hoge できる。", "noDiagramReason": "テスト用"},
    }


def errors_of(pr: dict) -> list[str]:
    schema = P.load_schema()
    return (P.schema_errors(pr, schema, schema)
            or P.rule_errors(pr, P.load_labels()) + P.limit_errors(pr, schema, schema))


class SchemaTest(unittest.TestCase):
    def test_valid_and_skeleton_pass(self):
        self.assertEqual(errors_of(valid()), [])
        self.assertEqual(errors_of(P.SKELETON), [])

    def test_every_component_has_a_label_and_every_impact_label_a_component(self):
        components = P.load_schema()["$defs"]["change"]["properties"]["component"]["enum"]
        labels = P.load_labels()
        self.assertEqual(
            {P.label_of(component) for component in components},
            {name for name in labels if name.startswith(P.IMPACT_PREFIX)},
        )

    def test_contributing_lists_the_same_components_and_kinds(self):
        """CONTRIBUTING.ja.md の表は説明で、名前の正は schema。食い違ったらここで落ちる。"""
        text = (P.HERE.parent.parent / "CONTRIBUTING.ja.md").read_text(encoding="utf-8")
        table = text[text.index("### コンポーネント"):text.index("### 変更の種類")]
        names = [row.split("|")[1].rstrip() for row in table.splitlines() if row.startswith("| ") and "---" not in row][1:]
        # 2 段目がラベルを持たず、3 段目がラベルを持つ単位になる所（名前 → 3 段目の頭に付けるもの）
        containers = {"built-in processors": "core/", "エディタ": "IDE plugin/エディタ/"}
        components, parent, group = [], None, None
        for name in names:
            if name.startswith(" 　└ "):  # 3 段目: ふつうは 2 段目に丸める
                if group in containers:
                    components.append(containers[group] + name.removeprefix(" 　└ "))
            elif name.startswith(" └ "):
                group = name.removeprefix(" └ ")
                if group not in containers:
                    components.append(f"{parent}/{group}")
            else:
                parent = name.strip()
                if parent not in ("core", "IDE plugin"):  # 中を分けているものは、それ自体を選べない
                    components.append(parent)
        change = P.load_schema()["$defs"]["change"]["properties"]
        self.assertEqual(components, change["component"]["enum"])
        kinds = text[text.index("### 変更の種類"):text.index("### 書く場所")]
        self.assertEqual(re.findall(r"^\| `(\w+)` \|", kinds, flags=re.MULTILINE), change["kind"]["enum"])

    def test_schema_uses_only_keywords_the_checker_reads(self):
        known = {"$schema", "$id", "$ref", "$defs", "title", "description", "type", "enum", "required", "properties",
                 "additionalProperties", "items", "minItems", "minLength", "minimum", "pattern", "x-limit", "x-limits"}

        def walk(node, inside_properties=False):
            if isinstance(node, dict):
                for key, value in node.items():
                    if not inside_properties:
                        self.assertIn(key, known)
                    if key != "x-limits":
                        walk(value, inside_properties=key in ("properties", "$defs") and not inside_properties)
            elif isinstance(node, list):
                for item in node:
                    walk(item)

        walk(P.load_schema())

    def test_reports_the_path_of_each_mistake(self):
        pr = valid()
        pr["impact"]["main"][0]["component"] = "cli"
        pr["impact"]["main"][0]["kind"] = "add"
        pr["tickets"][0]["url"] = "https://www.notion.so/x"
        pr["oops"] = 1
        del pr["verification"]
        found = "\n".join(errors_of(pr))
        for expected in ["$.impact.main[0].component", "$.impact.main[0].kind", "$.tickets[0].url",
                         "oops という項目は無い", "verification が無い"]:
            self.assertIn(expected, found)

    def test_title_needs_the_main_ticket(self):
        pr = valid()
        pr["title"] = "KATACHI-123: hoge"
        self.assertIn("主チケット KATACHI-12", "\n".join(errors_of(pr)))

    def test_breaking_rules(self):
        pr = valid()
        del pr["impact"]["main"][1]["after"]
        self.assertIn("breaking の変更には after が要る", "\n".join(errors_of(pr)))
        pr = valid()
        pr["impact"]["minor"].append(pr["impact"]["main"].pop(1))
        found = "\n".join(errors_of(pr))
        self.assertIn("breaking の変更は main", found)
        self.assertIn("highlight は main", found)
        pr = valid()
        pr["impact"]["main"][0]["before"] = "x"
        self.assertIn("before / after は breaking", "\n".join(errors_of(pr)))

    def test_a_diagram_mermaid_cannot_read_is_refused(self):
        pr = valid()
        pr["userFacingChanges"] = {"summary": "s", "diagram": 'flowchart LR\n a["x\\n(\\"y\\")"] --> b'}
        found = "\n".join(errors_of(pr))
        self.assertIn("#quot;", found)
        self.assertIn("<br/>", found)
        pr["userFacingChanges"]["diagram"] = 'flowchart LR\n a["x<br/>(#quot;y#quot;)"] --> b'
        self.assertEqual(errors_of(pr), [])

    def test_a_complex_change_needs_a_diagram(self):
        simple = {"component": "CLI", "kind": "new", "where": "x", "what": "y"}
        cases = [
            ([simple], None),
            ([simple, simple], None),
            ([simple, simple, simple], "メインの変更が 3 行ある"),
            ([simple, {**simple, "component": "docs"}], "メインの変更が 2 コンポーネントにまたがる"),
            ([{**simple, "breaking": True, "before": "a", "after": "b"}], "breaking の変更がある"),
        ]
        for main, reason in cases:
            pr = valid()
            pr["impact"]["main"] = main
            self.assertEqual(P.needs_diagram(pr), reason)
            del pr["userFacingChanges"]
            self.assertEqual(any("図" in error for error in errors_of(pr)), reason is not None)
            pr["userFacingChanges"] = {"summary": "s", "diagram": "flowchart LR\n a --> b"}
            self.assertEqual(errors_of(pr), [])
        pr["userFacingChanges"]["noDiagramReason"] = "x"
        self.assertIn("片方だけ", "\n".join(errors_of(pr)))

    def test_only_one_highlight_and_no_duplicate_ticket(self):
        pr = valid()
        pr["impact"]["main"][0]["highlight"] = True
        pr["tickets"].append({"id": "KATACHI-3", "url": URL})
        found = "\n".join(errors_of(pr))
        self.assertIn("highlight を付けられるのは 1 行だけ", found)
        self.assertIn("KATACHI-3 が 2 回ある", found)

    def test_load_pr_explains_how_to_fix(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "pr.json"
            with self.assertRaisesRegex(P.Problem, "skeleton"):
                P.load_pr(str(path))
            path.write_text("{", encoding="utf-8")
            with self.assertRaisesRegex(P.Problem, "JSON として読めない"):
                P.load_pr(str(path))
            path.write_text('{"title": "x"}', encoding="utf-8")
            with self.assertRaisesRegex(P.Problem, "tickets が無い"):
                P.load_pr(str(path))


class LimitTest(unittest.TestCase):
    PROSE = {"kind": "markdown", "charsPerLine": 100, "depth": 3, "lines": 30}

    def test_width_counts_what_the_reader_sees(self):
        self.assertEqual(P.text_width("あいう"), 3)
        self.assertEqual(P.text_width("abcd"), 2)
        self.assertEqual(P.text_width("**太字** と `code` と [リンク](https://example.com/a/very/long/url)"), 11)
        self.assertEqual(P.text_width("a<br>b"), 1)

    def test_every_limit_a_field_names_exists(self):
        schema = P.load_schema()
        named = set(re.findall(r'"x-limit": "(\w+)"', P.SCHEMA_FILE.read_text(encoding="utf-8")))
        self.assertEqual(named, set(schema["x-limits"]))

    def test_cells_have_a_budget(self):
        pr = valid()
        pr["impact"]["main"][0]["where"] = "あ" * 100
        self.assertEqual(errors_of(pr), [])
        pr["impact"]["main"][0]["where"] = "あ" * 101
        pr["impact"]["main"][0]["what"] = "い" * 151
        pr["title"] = "KATACHI-12: " + "う" * 60
        found = "\n".join(errors_of(pr))
        self.assertIn("$.impact.main[0].where: 101 文字ある（50 文字 × 2 行 = 100 文字まで）", found)
        self.assertIn("$.impact.main[0].what: 151 文字ある（50 文字 × 3 行 = 150 文字まで）", found)
        self.assertIn("$.title: 66 文字ある（60 文字 × 1 行 = 60 文字まで）", found)
        self.assertIn("<details> に移す", found)

    def test_bullets_have_a_length_and_a_depth(self):
        text = "- a\n  - b\n    - c\n      - d\n- " + "あ" * 101 + "\n\n- e\n    - f\n"
        found = P.markdown_errors(text, self.PROSE, "$.details")
        self.assertEqual(len(found), 2)
        self.assertIn("4 行目: 箇条書きが 4 階層ある（3 階層まで）", found[0])
        self.assertIn("5 行目: 101 文字ある（1 行 100 文字まで）", found[1])

    def test_bold_lead_in_is_refused(self):
        for line in ("- **hogehoge**。fugafuga。", "  * **見出し**: 説明", "1. **a** b"):
            self.assertIn("見出しを親の項目にし", "\n".join(P.markdown_errors(line, self.PROSE, "$")), line)
        for line in ("- **hogehoge**", "- hoge は **fuga** する", "**段落の太字**。つづき"):
            self.assertEqual(P.markdown_errors(line, self.PROSE, "$"), [], line)

    def test_code_tables_and_folded_parts_are_left_alone(self):
        long = "あ" * 200
        text = f"```\n{long}\n- **a** b\n```\n| {long} |\n<img src=\"{long}\">\n"
        self.assertEqual(P.markdown_errors(text, self.PROSE, "$"), [])
        lines = "\n".join(f"- {n}" for n in range(31))
        self.assertIn("<details> の外に 31 行ある（30 行まで）", P.markdown_errors(lines, self.PROSE, "$")[0])
        folded = f"- a\n\n<details>\n<summary>経緯</summary>\n\n{lines}\n\n</details>\n"
        self.assertEqual(P.markdown_errors(folded, self.PROSE, "$"), [])
        self.assertIn("1 行 100 文字まで", P.markdown_errors(f"<details>\n\n- {long}\n\n</details>", self.PROSE, "$")[0])

    def test_verification_items_are_checked_as_the_list_they_become(self):
        pr = valid()
        pr["verification"] = ["CLI: テスト（CI）\n  - **a**。b", "x" * 201]
        found = "\n".join(errors_of(pr))
        self.assertIn("$.verification の 2 行目: 「- **見出し**。説明」", found)
        self.assertIn("$.verification の 3 行目: 100.5 文字ある", found)


class BodyTest(unittest.TestCase):
    def body(self, pr: dict) -> str:
        return P.render_body(pr, REPO, "main")

    def test_body_follows_the_template(self):
        pr = valid()
        pr["header"] = "<!-- head -->"
        pr["footer"] = "foot"
        pr["details"] = "くわしく"
        pr["relatedPullRequests"] = [{"number": 7, "relation": "前提"}]
        body = self.body(pr)
        headings = [line for line in body.splitlines() if line.startswith("#")]
        self.assertEqual(headings, ["## チケット", "## 関連 PR", "## 影響範囲", "### メインの変更", "### 軽微な変更",
                                    "## テスト・動作確認", "## ユーザ目線での変化 詳細", "## 詳細"])
        self.assertTrue(body.startswith("<!-- head -->\n\n## チケット\n\n[KATACHI-12](" + URL + ")\n"))
        self.assertTrue(body.endswith("\n\nfoot\n"))
        self.assertIn(f"- [KATACHI-3]({URL})（背景の調査。関係するだけ）", body)
        self.assertIn("| [#7](https://github.com/TBSten/katachi/pull/7) | 前提 |", body)
        self.assertIn("### 軽微な変更\n\nなし\n", body)
        self.assertIn("## ユーザ目線での変化 詳細\n\nhoge できる。\n", body)

    def test_optional_sections_are_left_out(self):
        pr = valid()
        del pr["tickets"][1]
        body = self.body(pr)
        for absent in ["関連", "## 詳細"]:
            self.assertNotIn(absent, body)

    def test_impact_rows(self):
        body = self.body(valid())
        self.assertIn('| <img src="https://github.com/TBSten/katachi/raw/main/.github/badges/cli.svg" height="20" '
                      'alt="CLI"> | ➕&nbsp;new | `katachi hoge` | hoge する |', body)
        self.assertIn("| 🆙‼️&nbsp;update! | **ktFileContent** | enum の項目が deny by default に"
                      "<br>Before: <code>allow(a &#124; b)</code><br>After: <code>allow(a) { }</code> |", body)

    def test_header_keeps_the_column_as_wide_as_the_widest_badge(self):
        pr = valid()
        pr["impact"]["minor"] = [{"component": "CI・開発 (ユーザ影響無し)", "kind": "fix", "where": "x", "what": "y"}]
        main, minor = [line for line in self.body(pr).splitlines() if line.startswith("| コンポーネント<br>")]
        self.assertEqual(main.count("&nbsp;"), math.ceil(P.badge_width("konsist") / 3.5))
        self.assertEqual(minor.count("&nbsp;"), math.ceil(157 / 3.5))

    def test_user_facing_changes_sit_side_by_side(self):
        pr = valid()
        pr["userFacingChanges"] = {"summary": "変わる。", "beforeAfter": [{"before": "a\nb", "after": "c | d"}],
                                   "diagram": "flowchart LR\n    a --> b\n"}
        self.assertIn("変わる。\n\n| 今まで | これから |\n|---|---|\n| a<br>b | c \\| d |\n\n"
                      "```mermaid\nflowchart LR\n    a --> b\n```\n", self.body(pr))
        pr["userFacingChanges"]["beforeAfter"].append({"topic": "出力", "before": "x", "after": "y"})
        self.assertIn("| | 今まで | これから |\n|---|---|---|\n|  | a<br>b | c \\| d |\n| **出力** | x | y |", self.body(pr))
        del pr["userFacingChanges"]
        pr["impact"]["main"] = pr["impact"]["main"][:1]
        self.assertIn("## ユーザ目線での変化 詳細\n\nなし\n", self.body(pr))

    def test_first_row_is_bold_when_nothing_is_highlighted(self):
        pr = valid()
        del pr["impact"]["main"][1]["highlight"]
        self.assertIn("| **`katachi hoge`** |", self.body(pr))

    def test_badge_points_at_a_short_ascii_file_of_this_repository(self):
        self.assertIn('src="https://github.com/TBSten/katachi/raw/abc1234567/.github/badges/core-check.svg"',
                      P.badge("core/検査", REPO, "abc1234567"))
        components = P.load_schema()["$defs"]["change"]["properties"]["component"]["enum"]
        names = [P.badge_file(component) for component in components]
        self.assertEqual(len(set(names)), len(names))
        for name in names:
            self.assertRegex(name, r"^[a-z0-9-]{1,24}\.svg$")
        self.assertEqual(P.badge_file("core/processor API"), "core-processor-api.svg")
        self.assertEqual(P.badge_file("IDE plugin/エディタ/ガター"), "ide-editor-gutter.svg")

    def test_badge_of_a_retired_component_stays_for_the_pull_requests_that_point_at_it(self):
        components = P.load_schema()["$defs"]["change"]["properties"]["component"]["enum"]
        self.assertNotIn("IDE plugin", components)
        self.assertIn('fill="#5319e7"', P.generated_files()[P.BADGES_DIR / "ide-plugin.svg"])

    def test_files_made_from_the_ledger_are_up_to_date(self):
        """impact-components.json が正。schema の component・labels.json・バッジは、そこから作った物と同じ。"""
        self.assertEqual(P.stale_generated_files(), [],
                         "impact-components.json を変えたら `python3 .github/scripts/pr.py generate` で作り直す")
        wanted = P.generated_files()
        self.assertIn('fill="#1d76db"', wanted[P.BADGES_DIR / "core-dsl.svg"])
        self.assertIn('fill="#24292f"', wanted[P.BADGES_DIR / "ci-dev.svg"])  # 薄い地には濃い字

    def test_the_ledger_gives_the_components_in_order_and_cli_and_script_share_a_label(self):
        ledger = P.load_ledger()
        self.assertEqual(P.components_of(ledger), P.load_schema()["$defs"]["change"]["properties"]["component"]["enum"])
        self.assertEqual(P.label_of("CLI"), "影響:CLI・script")
        self.assertEqual(P.label_of("script"), "影響:CLI・script")
        self.assertEqual({P.badge_file("CLI"), P.badge_file("script")}, {"cli.svg", "script.svg"})

    def test_labels_json_is_the_ledger_then_the_hand_written_size_and_review_labels(self):
        extra = json.loads(P.EXTRA_LABELS_FILE.read_text(encoding="utf-8"))
        self.assertFalse([label for label in extra if label["name"].startswith(P.IMPACT_PREFIX)],
                         "影響:〜 は台帳に書く。labels.extra.json は規模・レビューだけ")
        names = list(P.load_labels())
        self.assertEqual(names[-len(extra):], [label["name"] for label in extra])
        self.assertEqual(len([n for n in names if n.startswith(P.IMPACT_PREFIX)]), len(P.load_ledger()["components"]))

    def test_ledger_errors_name_what_to_fix(self):
        entry = {"name": "a", "color": "1d76db", "description": "あ"}
        self.assertEqual(P.ledger_errors({"components": [entry]}), [])
        broken = [dict(entry, color="1D76DB"), dict(entry, description=""), dict(entry, name="a/b", badge="a")]
        messages = "\n".join(P.ledger_errors({"components": broken}))
        self.assertIn("color は小文字 6 桁", messages)
        self.assertIn("description が無い", messages)
        self.assertIn("コンポーネント 'a' が 2 回ある", messages)
        self.assertIn("バッジのファイル名 a.svg が 2 回ある", messages)
        typo = P.ledger_errors({"components": [dict(entry, colour="ffffff", badge="日本語"), entry | {"name": "b", "components": []}], "extra": 1})
        self.assertIn("'colour' は書けない", "\n".join(typo))
        self.assertIn("badge は英小文字・数字", "\n".join(typo))
        self.assertIn("components は空でない文字列の配列", "\n".join(typo))
        self.assertIn("'extra' は台帳に書けない", "\n".join(typo))
        multi = dict(entry, name="m", components=["x", "y"], badge="m")
        self.assertIn("components が複数のときは badge を書けない", "\n".join(P.ledger_errors({"components": [multi]})))

    def test_images_written_as_code_are_not_counted(self):
        self.assertEqual(P.image_count('<img src="a"> `<img>` ``a ` <img>``\n```html\n<img src="b">\n```\n<img src="c">'), 2)

    def test_cells_cannot_break_the_table(self):
        self.assertEqual(P.cell(" a|b\nc "), "a\\|b<br>c")

    def test_labels_come_from_main_only_and_merge_cli_and_script(self):
        pr = valid()
        pr["impact"]["minor"].append({"component": "docs", "kind": "fix", "where": "x", "what": "y"})
        self.assertEqual(P.impact_labels(pr), ["影響:CLI・script", "影響:konsist"])


class FakeGitHub:
    """gh api の呼び出しを受けて、PR 1 本ぶんの状態を持つ。"""

    def __init__(self, existing: bool = False, mangle=None, labels: list[str] | None = None):
        self.pr = {"number": 5, "html_url": "https://github.com/TBSten/katachi/pull/5", "body": "old"} if existing else None
        self.mangle = mangle
        self.labels = labels or []
        self.calls: list[tuple[str, str]] = []

    def __call__(self, *args, stdin=None, check=True):
        if args[0] == "git":
            return subprocess.CompletedProcess(args, 0, "", "")
        _, _, _, method, path, *_ = args
        payload = json.loads(stdin) if stdin else None
        self.calls.append((method, path))
        out: object = {}
        if method == "GET" and "/pulls?" in path:
            out = [self.pr] if self.pr else []
        elif method == "POST" and path.endswith("/pulls"):
            self.pr = {"number": 5, "html_url": "https://github.com/TBSten/katachi/pull/5", "body": "replaced"}
            out = self.pr
        elif method == "PATCH":
            self.pr["body"] = self.mangle(payload["body"]) if self.mangle else payload["body"]
            out = self.pr
        elif method == "GET" and path.endswith("/pulls/5"):
            out = {"body_html": self.pr["body"]}
        elif method == "GET" and path.endswith("/issues/5/labels"):
            out = [{"name": name} for name in self.labels]
        elif method == "GET" and "/labels?" in path:
            out = [{"name": "影響:konsist"}]
        elif method == "POST" and path.endswith("/issues/5/labels"):
            self.labels += payload["labels"]
        elif method == "DELETE":
            self.labels = [name for name in self.labels if not path.endswith(P.quote(name, safe=""))]
        elif path.endswith("/requested_reviewers"):
            return subprocess.CompletedProcess(args, 1, "", "Review cannot be requested from pull request author.")
        return subprocess.CompletedProcess(args, 0, json.dumps(out), "")


class OpenTest(unittest.TestCase):
    ide_plugin_changed = False

    def open(self, github: FakeGitHub, pr: dict | None = None, dry_run: bool = False) -> tuple[int, str]:
        saved = {name: getattr(P, name) for name in ("run", "repo_name", "current_branch", "commit_if_dirty",
                                                       "review_warnings", "push", "badge_ref", "needs_ide_plugin_check")}
        self.addCleanup(lambda: [setattr(P, name, value) for name, value in saved.items()])
        P.run = github
        P.repo_name = lambda: REPO
        P.current_branch = lambda base: "claude/KATACHI-12-cli-hoge"
        P.commit_if_dirty = lambda pr, dry_run: "コミットしていない変更は無い"
        P.review_warnings = lambda base: []
        P.needs_ide_plugin_check = lambda base: self.ide_plugin_changed
        P.badge_ref = lambda base, components: "main"
        P.push = lambda branch: github.calls.append(("push", branch))
        lines: list[str] = []
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "pr.json"
            path.write_text(json.dumps(pr or valid()), encoding="utf-8")
            code = P.open_pr(str(path), dry_run=dry_run, out=lines.append)
        return code, "\n".join(lines)

    def test_creates_then_resends_the_whole_body(self):
        github = FakeGitHub()
        code, output = self.open(github)
        self.assertEqual(code, 0)
        self.assertEqual(github.pr["body"], P.render_body(valid(), REPO, "main"))
        methods = [method for method, _ in github.calls]
        self.assertLess(methods.index("push"), methods.index("POST"))
        self.assertLess(methods.index("POST"), methods.index("PATCH"))
        self.assertIn("作った https://github.com/TBSten/katachi/pull/5", output)
        self.assertIn("画像 3/3", output)
        self.assertEqual(github.labels, ["影響:CLI・script", "影響:konsist"])
        # 影響:CLI・script はリポジトリに無かったので、灰色で勝手に作られる前に作る
        self.assertIn(("POST", "repos/TBSten/katachi/labels"), github.calls)
        self.assertIn("レビュー依頼は断られたので飛ばした", output)

    def test_second_run_updates_instead_of_creating(self):
        github = FakeGitHub(existing=True, labels=["影響:docs", "規模:小", "影響:konsist"])
        code, output = self.open(github)
        self.assertEqual(code, 0)
        self.assertNotIn(("POST", "repos/TBSten/katachi/pulls"), github.calls)
        self.assertIn("既にあるので更新する", output)
        self.assertEqual(sorted(github.labels), ["影響:CLI・script", "影響:konsist", "規模:小"])
        self.assertIn("付けた: 影響:CLI・script / 外した: 影響:docs", output)

    def test_reports_a_body_that_was_rewritten_on_the_way(self):
        code, output = self.open(FakeGitHub(mangle=lambda body: body.replace("<img", "`&lt;img")))
        self.assertEqual(code, 1)
        self.assertIn("送った本文と違う", output)
        self.assertIn("入った: | `&lt;img", output)
        self.assertIn("3 個のうち 0 個しか描かれていない", output)

    def test_a_rewritten_footer_is_only_a_notice(self):
        pr = valid()
        pr["footer"] = "generated\n\nhttps://example.com/session"
        github = FakeGitHub(mangle=lambda body: body.replace("generated\n\n", "") + "\n---\n_Generated_\n")
        code, output = self.open(github, pr)
        self.assertEqual(code, 0)
        self.assertIn("注意: 本文の末尾（footer）が書き換えられた", output)
        self.assertIn("_Generated_", output)
        self.assertNotIn("直すこと", output)

    def test_next_steps_name_the_notion_calls_in_order(self):
        _, output = self.open(FakeGitHub())
        steps = output[output.index("このあとやること"):]
        self.assertIn(f'page_id={URL} command=update_properties properties={{"PR": '
                      '"https://github.com/TBSten/katachi/pull/5", "ステータス": "人間:レビュー中", "Next": ""}', steps)
        self.assertEqual(steps.count("command=update_properties"), 1)  # handled: false のチケットは更新しない
        self.assertLess(steps.index("notion-update-page"), steps.index("subscribe_pr_activity"))
        self.assertIn("owner=TBSten repo=katachi pullNumber=5", steps)

    def test_next_steps_ask_for_the_ide_plugin_check_only_when_the_plugin_changed(self):
        _, output = self.open(FakeGitHub())
        self.assertNotIn("ide-plugin-check.yml", output)
        self.ide_plugin_changed = True
        _, output = self.open(FakeGitHub())
        self.assertIn("gh api -X POST repos/TBSten/katachi/actions/workflows/ide-plugin-check.yml/dispatches "
                      "-f ref=claude/KATACHI-12-cli-hoge`", output)

    def test_dry_run_writes_nothing(self):
        github = FakeGitHub()
        code, output = self.open(github, dry_run=True)
        self.assertEqual((code, github.calls), (0, []))
        self.assertIn("## 影響範囲", output)


class GitTest(unittest.TestCase):
    """本物の git を、一時リポジトリで動かす。"""

    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.addCleanup(os.chdir, Path.cwd())
        os.chdir(self.directory.name)
        for args in (["init", "-q", "-b", "main"], ["config", "user.email", "t@example.com"],
                     ["config", "user.name", "t"], ["commit", "-q", "--allow-empty", "-m", "init"],
                     ["checkout", "-q", "-b", "work"]):
            subprocess.run(["git", *args], check=True)

    def test_refuses_the_base_branch(self):
        subprocess.run(["git", "checkout", "-q", "main"], check=True)
        with self.assertRaisesRegex(P.Problem, "マージ先の main"):
            P.current_branch("main")
        self.assertEqual(P.current_branch("develop"), "main")

    def test_commits_what_is_left(self):
        pr = valid()
        self.assertEqual(P.commit_if_dirty(pr, dry_run=False), "コミットしていない変更は無い")
        Path("a.txt").write_text("a", encoding="utf-8")
        with self.assertRaisesRegex(P.Problem, "commit.message"):
            P.commit_if_dirty(pr, dry_run=False)
        pr["commit"] = {"message": "KATACHI-12: a\n\nTrailer: x"}
        self.assertIn("dry-run", P.commit_if_dirty(pr, dry_run=True))
        self.assertIn("1 個のファイルをコミットした", P.commit_if_dirty(pr, dry_run=False))
        self.assertEqual(P.git("log", "-1", "--format=%B"), "KATACHI-12: a\n\nTrailer: x")
        self.assertEqual(P.git("status", "--porcelain"), "")

    def test_stops_before_committing_a_secret(self):
        pr = copy.deepcopy(valid())
        pr["commit"] = {"message": "KATACHI-12: a"}
        Path(".env").write_text("TOKEN=x", encoding="utf-8")
        with self.assertRaisesRegex(P.Problem, r"\.env"):
            P.commit_if_dirty(pr, dry_run=False)
        self.assertEqual(P.git("diff", "--cached", "--name-only"), "")
        self.assertEqual(P.git("log", "--oneline").count("\n"), 0)

    def test_push_retries_a_failure_that_is_not_a_rejection_then_gives_up(self):
        waits: list[int] = []
        with self.assertRaisesRegex(P.Problem, "push できなかった"):
            P.push("work", sleep=waits.append)  # origin が無い → 通信の失敗と同じ扱いでやり直す
        self.assertEqual(waits, P.PUSH_RETRY_WAITS)

    def test_ide_plugin_check_is_needed_for_the_code_of_the_plugin_only(self):
        subprocess.run(["git", "update-ref", "refs/remotes/origin/main", "main"], check=True)
        for path, needed in [("docs/a.md", False), ("katachi-intellij-plugin/SCREENS.md", False),
                             ("katachi-intellij-plugin/build.gradle.kts", True), (P.IDE_PLUGIN_CHECK, True)]:
            with self.subTest(path):
                subprocess.run(["git", "checkout", "-q", "-B", "work", "main"], check=True)
                Path(path).parent.mkdir(parents=True, exist_ok=True)
                Path(path).write_text("a", encoding="utf-8")
                subprocess.run(["git", "add", "-A"], check=True)
                subprocess.run(["git", "commit", "-q", "-m", "a"], check=True)
                self.assertEqual(P.needs_ide_plugin_check("main"), needed)

    def test_badge_ref_is_the_base_once_the_badges_are_there(self):
        self.assertRegex(P.badge_ref("main", {"docs"}), r"^[0-9a-f]{10}$")
        subprocess.run(["git", "checkout", "-q", "main"], check=True)
        Path(".github/badges").mkdir(parents=True)
        Path(".github/badges/docs.svg").write_text("<svg/>", encoding="utf-8")
        subprocess.run(["git", "add", "-A"], check=True)
        subprocess.run(["git", "commit", "-q", "-m", "badges"], check=True)
        subprocess.run(["git", "update-ref", "refs/remotes/origin/main", "HEAD"], check=True)
        self.assertEqual(P.badge_ref("main", {"docs"}), "main")

    def test_badge_ref_is_the_commit_while_one_badge_is_only_in_this_pr(self):
        subprocess.run(["git", "checkout", "-q", "main"], check=True)
        Path(".github/badges").mkdir(parents=True)
        Path(".github/badges/docs.svg").write_text("<svg/>", encoding="utf-8")
        subprocess.run(["git", "add", "-A"], check=True)
        subprocess.run(["git", "commit", "-q", "-m", "badges"], check=True)
        subprocess.run(["git", "update-ref", "refs/remotes/origin/main", "HEAD"], check=True)
        # docs.svg is on the base but json.svg is not: reading it from the base would draw a broken image
        self.assertRegex(P.badge_ref("main", {"docs", "json"}), r"^[0-9a-f]{10}$")

    def test_repo_name_from_origin(self):
        for url in ("https://github.com/TBSten/katachi", "https://github.com/TBSten/katachi.git",
                    "git@github.com:TBSten/katachi.git"):
            subprocess.run(["git", "remote", "remove", "origin"], capture_output=True)
            subprocess.run(["git", "remote", "add", "origin", url], check=True)
            saved = {key: os.environ.pop(key, None) for key in ("GH_REPO", "GITHUB_REPOSITORY")}
            try:
                self.assertEqual(P.repo_name(), "TBSten/katachi")
            finally:
                os.environ.update({key: value for key, value in saved.items() if value})


if __name__ == "__main__":
    unittest.main()

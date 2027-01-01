#!/usr/bin/env python3
"""pull request を出す。コミット・push・PR の作成（あれば更新）・ラベル・assignee までを 1 回で行う。

    pr.py skeleton              中身を書く JSON のひな形を出す
    pr.py check <pr.json>       JSON を確かめ、組み立てた本文を出す（何も書き換えない）
    pr.py open <pr.json>        下の手順を上から全部やる
    pr.py open <pr.json> --dry-run   何をするかだけ出す（コミット・push・GitHub への書き込みをしない）
    pr.py generate              impact-components.json（影響コンポーネントの台帳）から、pr.schema.json の component・
                                .github/labels.json・.github/badges/ を作り直す
    pr.py generate --check      作り直さず、今のファイルが台帳どおりかだけ見る（違えば 1 で終わる）

open の手順:
    1. JSON を pr.schema.json と決まりで確かめる（タイトルのチケット番号・breaking の Before / After・
       欄ごとの長さの上限・複雑な PR の図 など）
    2. コミットしていない変更があれば commit.message でコミットする
    3. push する（通信の失敗は 4 回までやり直す）
    4. 今のブランチの open な PR を探し、無ければ作る。あればタイトルと本文を更新する
    5. 本文を全文送り直し、GitHub に入った本文が送ったままか、画像が画像として描かれたかを確かめる
    6. 「メインの変更」のコンポーネントから 影響:〜 ラベルをそろえる（規模:〜 と レビュー:〜 は workflow が付ける）
    7. assignee を付け、レビューを頼む
    8. このあと人や agent がやること（Notion のチケットの更新など）を、順番つきで出す

何度実行しても同じ結果になる（PR を二重に作らない）。途中で止まったら、直してもう一度実行する。
JSON に書くのは差分を読んで決めることだけ。形は pr.schema.json、書き方の決まりは CONTRIBUTING.ja.md の「影響範囲を書く」。
JSON は .local/pr/ のような、コミットしない場所に置く。

gh（GH_TOKEN か gh auth login）と git が要る。リポジトリは GH_REPO、無ければ origin の URL から決める。
"""

import functools
import json
import math
import os
import re
import subprocess
import sys
import time
import unicodedata
from pathlib import Path
from urllib.parse import quote

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
SCHEMA_FILE = HERE / "pr.schema.json"
# 影響コンポーネントの正（台帳）。pr.schema.json の component・labels.json の影響の行・バッジはここから作る。
COMPONENTS_FILE = ROOT / "impact-components.json"
LABELS_FILE = HERE.parent / "labels.json"
# 台帳に入らないラベル（規模・レビュー）。手で書き、generate が labels.json の後ろに並べる。
EXTRA_LABELS_FILE = HERE.parent / "labels.extra.json"
BADGES_DIR = HERE.parent / "badges"

IMPACT_PREFIX = "影響:"
DEFAULT_BASE = "main"
IDE_PLUGIN_CHECK = ".github/workflows/ide-plugin-check.yml"
DEFAULT_ASSIGNEES = ["TBSten"]
KIND_EMOJI = {"new": "➕", "update": "🆙", "fix": "🐛", "delete": "🗑️"}
# レビューしにくくなる大きさ（巡回の点検と同じ目安）。超えても止めずに知らせる。
# 影響範囲がこれ以上なら、「ユーザ目線での変化」に図を求める。
DIAGRAM_FROM_CHANGES = 3
DIAGRAM_FROM_COMPONENTS = 2
MAX_COMMITS = 20
MAX_LINES_PER_COMMIT = 500
PUSH_RETRY_WAITS = [2, 4, 8, 16]
# `git add -A` で入ってはいけないもの。入りそうなら止める。
SECRET_PATHS = re.compile(
    r"(^|/)(\.env(\.[^/]*)?|credentials\.json|settings\.local\.json|id_[a-z0-9]+|[^/]*\.(pem|p12|keystore|jks))$"
)

SKELETON = {
    "$schema": "../../.github/scripts/pr.schema.json",
    "title": "KATACHI-000: 何をしたか",
    "commit": {"message": "KATACHI-000: 何をしたか"},
    "tickets": [
        {"id": "KATACHI-000", "url": "https://app.notion.com/p/00000000000000000000000000000000"},
    ],
    "impact": {
        "main": [
            {"component": "CLI", "kind": "new", "where": "`katachi hoge`", "what": "hoge する"},
        ],
        "minor": [],
    },
    "verification": ["CLI: `HogeSpec` 3 件（手元）"],
    "userFacingChanges": {
        "summary": "だれの何が変わるか。",
        "beforeAfter": [{"before": "今までのやり方・見え方", "after": "これからのやり方・見え方"}],
    },
    "details": "何をしたか・なぜか・気になる点。",
}


class Problem(Exception):
    """利用者が直せる失敗。メッセージをそのまま出して終わる。"""


# ---------------------------------------------------------------- JSON の確かめ


def load_schema() -> dict:
    return json.loads(SCHEMA_FILE.read_text(encoding="utf-8"))


def load_labels() -> dict[str, dict]:
    return {label["name"]: label for label in json.loads(LABELS_FILE.read_text(encoding="utf-8"))}


# ---------------------------------------------------------------- 影響コンポーネントの台帳


LEDGER_ENTRY_KEYS = {"name", "components", "color", "description", "badge"}


@functools.cache
def load_ledger() -> dict:
    ledger = json.loads(COMPONENTS_FILE.read_text(encoding="utf-8"))
    errors = ledger_errors(ledger)
    if errors:
        raise Problem(f"{COMPONENTS_FILE.name} を直してください:\n" + "\n".join(f"  - {e}" for e in errors))
    return ledger


def ledger_errors(ledger: dict) -> list[str]:
    """台帳の決まり。名前と badge は重ならず、色は 6 桁の 16 進、説明は空でない。"""
    errors, names, badges_seen = [], [], []
    for key in sorted(set(ledger) - {"components", "retired"}):
        errors.append(f"{key!r} は台帳に書けない（書けるのは components と retired）")
    for index, entry in enumerate(ledger["components"]):
        at = f"components[{index}] {entry.get('name')!r}"
        for key in sorted(set(entry) - LEDGER_ENTRY_KEYS):
            errors.append(f"{at}: {key!r} は書けない（書けるのは {' / '.join(sorted(LEDGER_ENTRY_KEYS))}）")
        if not isinstance(entry.get("name"), str) or not entry["name"]:
            errors.append(f"{at}: name は空でない文字列で書く")
            continue
        if "badge" in entry and not re.fullmatch(r"[a-z0-9-]{1,24}", str(entry["badge"])):
            errors.append(f"{at}: badge は英小文字・数字・「-」だけの 24 文字までで書く（日本語の名前の URL は画像が潰れる）")
        if "components" in entry and not (isinstance(entry["components"], list) and entry["components"]
                                          and all(isinstance(c, str) and c for c in entry["components"])):
            errors.append(f"{at}: components は空でない文字列の配列で書く")
            continue
        if not re.fullmatch(r"[0-9a-f]{6}", entry.get("color", "")):
            errors.append(f"{at}: color は小文字 6 桁の 16 進で書く")
        if not entry.get("description"):
            errors.append(f"{at}: description が無い")
        components = entry.get("components", [entry["name"]])
        if len(components) > 1 and "badge" in entry:
            errors.append(f"{at}: components が複数のときは badge を書けない（バッジはコンポーネントごとに名前から決まる）")
        names += components
        badges_seen += [badge_file(component, entry) for component in components]
    for name, color in ledger.get("retired", {}).items():
        if not re.fullmatch(r"[0-9a-f]{6}", str(color)):
            errors.append(f"retired[{name!r}]: 色は小文字 6 桁の 16 進で書く")
    errors += [f"コンポーネント {name!r} が 2 回ある" for name in sorted({n for n in names if names.count(n) > 1})]
    errors += [f"バッジのファイル名 {name} が 2 回ある" for name in sorted({n for n in badges_seen if badges_seen.count(n) > 1})]
    return errors


def components_of(ledger: dict) -> list[str]:
    """JSON の component に書ける名前。台帳の順。"""
    return [component for entry in ledger["components"] for component in entry.get("components", [entry["name"]])]


def entry_of(component: str, ledger: dict | None = None) -> dict:
    for entry in (ledger or load_ledger())["components"]:
        if component in entry.get("components", [entry["name"]]):
            return entry
    raise Problem(f"コンポーネント {component!r} が {COMPONENTS_FILE.name} に無い")


def one_line(obj: dict) -> str:
    return "{ " + ", ".join(f'"{key}": {json.dumps(value, ensure_ascii=False)}' for key, value in obj.items()) + " }"


def render_labels(ledger: dict) -> str:
    """labels.json の中身。台帳の影響の行、手書きの規模・レビューの行の順。1 ラベル 1 行。"""
    labels = [{"name": IMPACT_PREFIX + entry["name"], "color": entry["color"], "description": entry["description"]}
              for entry in ledger["components"]]
    labels += json.loads(EXTRA_LABELS_FILE.read_text(encoding="utf-8"))
    return "[\n" + ",\n".join("  " + one_line(label) for label in labels) + "\n]\n"


def render_schema(ledger: dict) -> str:
    """pr.schema.json の中身。component の enum だけを台帳から入れ替える。"""
    schema = load_schema()
    schema["$defs"]["change"]["properties"]["component"]["enum"] = components_of(ledger)
    return json.dumps(schema, ensure_ascii=False, indent=2) + "\n"


def generated_files() -> dict[Path, str]:
    """台帳から作るファイルの全部（パス → 中身）。バッジは台帳の分と、もう選べないコンポーネントの分。"""
    ledger = load_ledger()
    files = {SCHEMA_FILE: render_schema(ledger), LABELS_FILE: render_labels(ledger)}
    for entry in ledger["components"]:
        for component in entry.get("components", [entry["name"]]):
            files[BADGES_DIR / badge_file(component, entry)] = badge_svg(component, entry["color"])
    for component, color in ledger.get("retired", {}).items():
        files[BADGES_DIR / badge_file(component)] = badge_svg(component, color)
    return files


def stale_generated_files() -> list[str]:
    """今のファイルが台帳から作ったものと違う所（足りない・違う・余る）。"""
    wanted = generated_files()
    problems = []
    for path, text in wanted.items():
        if not path.exists():
            problems.append(f"{path.relative_to(ROOT)} が無い")
        elif path.read_text(encoding="utf-8") != text:
            problems.append(f"{path.relative_to(ROOT)} が台帳と違う")
    problems += [f"{path.relative_to(ROOT)} が台帳に無い" for path in sorted(BADGES_DIR.glob("*.svg")) if path not in wanted]
    return problems


def write_generated() -> None:
    wanted = generated_files()
    BADGES_DIR.mkdir(exist_ok=True)
    for stale in BADGES_DIR.glob("*.svg"):
        if stale not in wanted:
            stale.unlink()
    for path, text in wanted.items():
        path.write_text(text, encoding="utf-8")
    print(f"{len(wanted)} 個のファイルを {COMPONENTS_FILE.name} から作った（schema・labels.json・バッジ {len(wanted) - 2} 個）")


def schema_errors(value, schema: dict, root: dict, path: str = "$") -> list[str]:
    """pr.schema.json が使っている語だけを見る、小さな JSON Schema の検査。"""
    if "$ref" in schema:
        target = root
        for key in schema["$ref"].removeprefix("#/").split("/"):
            target = target[key]
        return schema_errors(value, target, root, path)
    errors = []
    if "enum" in schema and value not in schema["enum"]:
        return [f"{path}: {value!r} は選べない。選べるのは {' / '.join(map(str, schema['enum']))}"]
    kind = schema.get("type")
    types = {"object": dict, "array": list, "string": str, "boolean": bool, "integer": int}
    if kind and (not isinstance(value, types[kind]) or (kind == "integer" and isinstance(value, bool))):
        return [f"{path}: {kind} でなければならない（今は {type(value).__name__}）"]
    if isinstance(value, str):
        if len(value) < schema.get("minLength", 0):
            errors.append(f"{path}: 空にできない")
        if "pattern" in schema and not re.search(schema["pattern"], value):
            errors.append(f"{path}: {value!r} が形 {schema['pattern']} に合わない")
    if isinstance(value, int) and not isinstance(value, bool) and value < schema.get("minimum", value):
        errors.append(f"{path}: {schema['minimum']} 以上でなければならない")
    if isinstance(value, list):
        if len(value) < schema.get("minItems", 0):
            errors.append(f"{path}: {schema['minItems']} 個以上要る")
        for index, item in enumerate(value):
            errors += schema_errors(item, schema.get("items", {}), root, f"{path}[{index}]")
    if isinstance(value, dict):
        properties = schema.get("properties", {})
        for name in schema.get("required", []):
            if name not in value:
                errors.append(f"{path}: {name} が無い")
        for name, item in value.items():
            if name in properties:
                errors += schema_errors(item, properties[name], root, f"{path}.{name}")
            elif schema.get("additionalProperties") is False:
                errors.append(f"{path}: {name} という項目は無い。あるのは {' / '.join(properties)}")
    return errors


def text_width(markdown: str) -> float:
    """読む人に見える長さ。全角 1 文字を 1、半角 1 文字を 0.5 と数える。記号とリンクの URL は数えない。"""
    text = re.sub(r"!?\[([^\]]*)\]\([^)]*\)", r"\1", markdown)
    text = re.sub(r"<[^>]+>|\*\*|`", "", text)
    return sum(1 if unicodedata.east_asian_width(char) in "WF" else 0.5 for char in text.strip())


def text_errors(value: str, limit: dict, path: str) -> list[str]:
    lines = value.strip().splitlines()
    budget = limit["charsPerLine"] * limit["lines"]
    width = text_width(value.replace("\n", ""))
    errors = []
    if len(lines) > limit["lines"]:
        errors.append(f"{path}: {len(lines)} 行ある（{limit['lines']} 行まで）")
    if width > budget:
        errors.append(f"{path}: {width:g} 文字ある（{limit['charsPerLine']} 文字 × {limit['lines']} 行 = {budget} 文字まで）。"
                      "短くし、収まらない分は details の <details> に移す")
    return errors


BULLET = re.compile(r"^(\s*)(?:[-*+]|\d+[.)])\s+(.*)$")


def markdown_errors(value: str, limit: dict, path: str) -> list[str]:
    """自由に書く Markdown の決まり: 1 行の長さ・箇条書きの階層・見える行数・太字の書き出し。

    コードの囲み・表・HTML だけの行は長さを見ない。<details> の中は「見える行数」に数えない。
    """
    errors = []
    fence, folded, visible, indents = None, 0, 0, []
    for number, line in enumerate(value.splitlines(), 1):
        stripped = line.strip()
        at = f"{path} の {number} 行目"
        marker = re.match(r"(```+|~~~+)", stripped)
        if fence:
            if marker and marker.group(1).startswith(fence):
                fence = None
            continue
        folded += len(re.findall(r"<details\b", stripped)) - len(re.findall(r"</details>", stripped))
        if not stripped:
            continue
        if not folded and not stripped.startswith("</details>"):
            visible += 1
        if marker:
            fence = marker.group(1)[:3]
            continue
        if stripped.startswith(("|", "<", "![")):
            indents = [] if not line.startswith(" ") else indents
            continue
        bullet = BULLET.match(line)
        text = bullet.group(2) if bullet else stripped.lstrip("#").strip()
        if bullet:
            indent = len(bullet.group(1).expandtabs(4))
            while indents and indents[-1] >= indent:
                indents.pop()
            indents.append(indent)
            if len(indents) > limit["depth"]:
                errors.append(f"{at}: 箇条書きが {len(indents)} 階層ある（{limit['depth']} 階層まで）: {text[:20]}…")
            if re.match(r"\*\*[^*]+\*\*\s*\S", text):
                errors.append(f"{at}: 「- **見出し**。説明」の形は使わない。見出しを親の項目にし、説明を子の項目に分ける: {text[:20]}…")
        elif not line.startswith(" "):
            indents = []
        width = text_width(text)
        if width > limit["charsPerLine"]:
            errors.append(f"{at}: {width:g} 文字ある（1 行 {limit['charsPerLine']} 文字まで）。"
                          f"子の項目に分けるか、<details> に移す: {text[:20]}…")
    if visible > limit["lines"]:
        errors.append(f"{path}: <details> の外に {visible} 行ある（{limit['lines']} 行まで）。"
                      "経緯・補足・ログは <details><summary>…</summary> … </details> に入れる")
    return errors


def limit_errors(value, schema: dict, root: dict, path: str = "$") -> list[str]:
    """schema の x-limit が付いた項目の長さを見る（上限の中身は schema の x-limits）。"""
    if "$ref" in schema:
        target = root
        for key in schema["$ref"].removeprefix("#/").split("/"):
            target = target[key]
        return limit_errors(value, target, root, path)
    errors = []
    if "x-limit" in schema:
        limit = root["x-limits"][schema["x-limit"]]
        if limit["kind"] == "text":
            errors += text_errors(value, limit, path)
        else:
            # 項目の配列は、本文に出るときと同じ箇条書きにして見る
            text = "\n".join(f"- {item.strip()}" for item in value) if isinstance(value, list) else value
            errors += markdown_errors(text, limit, path)
    elif isinstance(value, list):
        for index, item in enumerate(value):
            errors += limit_errors(item, schema.get("items", {}), root, f"{path}[{index}]")
    elif isinstance(value, dict):
        for name, item in value.items():
            if name in schema.get("properties", {}):
                errors += limit_errors(item, schema["properties"][name], root, f"{path}.{name}")
    return errors


def rule_errors(pr: dict, labels: dict[str, dict]) -> list[str]:
    """schema では書けない決まり。"""
    errors = []
    main_ticket = pr["tickets"][0]
    if not re.search(rf"{main_ticket['id']}(?![0-9])", pr["title"]):
        errors.append(f"$.title: 主チケット {main_ticket['id']}（tickets の先頭）の番号が入っていない")
    if main_ticket.get("handled") is False:
        errors.append("$.tickets[0]: 主チケットは handled を false にできない")
    ids = [ticket["id"] for ticket in pr["tickets"]]
    for ticket_id in sorted({i for i in ids if ids.count(i) > 1}):
        errors.append(f"$.tickets: {ticket_id} が 2 回ある")
    for group in ("main", "minor"):
        for index, change in enumerate(pr["impact"][group]):
            at = f"$.impact.{group}[{index}]"
            if label_of(change["component"]) not in labels:
                errors.append(f"{at}.component: ラベル {label_of(change['component'])} が .github/labels.json に無い")
            if change.get("breaking"):
                if group != "main":
                    errors.append(f"{at}: breaking の変更は main（メインの変更）に書く")
                for side in ("before", "after"):
                    if side not in change:
                        errors.append(f"{at}: breaking の変更には {side} が要る")
            elif "before" in change or "after" in change:
                errors.append(f"{at}: before / after は breaking が true のときだけ書く")
            if change.get("highlight") and group != "main":
                errors.append(f"{at}: highlight は main（メインの変更）にだけ付けられる")
    user = pr.get("userFacingChanges", {})
    if "diagram" in user and "noDiagramReason" in user:
        errors.append("$.userFacingChanges: diagram と noDiagramReason は片方だけ書く")
    errors.extend(mermaid_problems(user.get("diagram", "")))
    reason = needs_diagram(pr)
    if reason and "diagram" not in user and "noDiagramReason" not in user:
        errors.append(f"$.userFacingChanges: {reason}ので、変化を表す図（diagram に mermaid）が要る。"
                      "入れないなら noDiagramReason に理由を書く")
    if sum(1 for change in pr["impact"]["main"] if change.get("highlight")) > 1:
        errors.append("$.impact.main: highlight を付けられるのは 1 行だけ")
    return errors


def load_pr(path: str) -> dict:
    try:
        pr = json.loads(Path(path).read_text(encoding="utf-8"))
    except FileNotFoundError:
        raise Problem(f"{path} が無い。`pr.py skeleton` でひな形を作れる") from None
    except json.JSONDecodeError as error:
        raise Problem(f"{path} が JSON として読めない: {error}") from None
    schema = load_schema()
    errors = schema_errors(pr, schema, schema)
    if not errors:
        errors = rule_errors(pr, load_labels()) + limit_errors(pr, schema, schema)
    if errors:
        raise Problem(f"{path} を直してください（形は {SCHEMA_FILE.name}）:\n" + "\n".join(f"  - {e}" for e in errors))
    return pr


# ---------------------------------------------------------------- 本文


def label_of(component: str) -> str:
    """コンポーネントに付く影響ラベル。CLI と script のように、1 つのラベルを分け合うものがある。"""
    return IMPACT_PREFIX + entry_of(component)["name"]


def impact_labels(pr: dict) -> list[str]:
    """付けるラベル。「メインの変更」に出るコンポーネントの分だけ。"""
    names = []
    for change in pr["impact"]["main"]:
        name = label_of(change["component"])
        if name not in names:
            names.append(name)
    return names


def badge_file(component: str, entry: dict | None = None) -> str:
    """バッジのファイル名。英数字と「-」だけの短い名前にする。

    URL に長いエンコード済みの文字列（日本語のファイル名など）があると、クラウドの実行環境から
    書いたときに <img> ごと文字に変えられて描かれない。
    """
    if entry is None:
        try:
            entry = entry_of(component)
        except Problem:  # もう選べないコンポーネント（台帳の retired）
            entry = {}
    # 名前に日本語が入るものは、台帳の badge で決める。ほかは小文字にして記号を「-」にしたもの。
    name = (entry.get("badge") if entry.get("components") is None else None) \
        or re.sub(r"[^a-z0-9]+", "-", component.lower()).strip("-")
    return f"{name}.svg"


def badge_width(component: str) -> int:
    return round(sum(6.6 if ord(char) < 0x2E80 and char != "・" else 11 for char in component) + 14)


def badge_svg(component: str, color: str) -> str:
    """コンポーネントの名前を、ラベルの色の地に書いた画像。字の幅は見積もり（全角 11px・半角 6.6px）。"""
    width = badge_width(component)
    red, green, blue = (int(color[i:i + 2], 16) for i in (0, 2, 4))
    ink = "#24292f" if (red * 299 + green * 587 + blue * 114) / 1000 > 150 else "#ffffff"
    text = component.replace("&", "&amp;").replace("<", "&lt;")
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="20" role="img" aria-label="{text}">\n'
        f'  <title>{text}</title>\n'
        f'  <rect width="{width}" height="20" rx="3" fill="#{color}"/>\n'
        f'  <text x="{width / 2:g}" y="14" fill="{ink}" text-anchor="middle" font-size="11"\n'
        f'        font-family="Verdana,Geneva,DejaVu Sans,sans-serif">{text}</text>\n'
        "</svg>\n"
    )


def badge(component: str, repo: str, ref: str) -> str:
    # 画像はこのリポジトリに置いたものを指す。外のサービス（shields.io）の画像は、
    # クラウドの実行環境から書くと <img> ごと文字に変えられて描かれない。
    return (f'<img src="https://github.com/{repo}/raw/{ref}/.github/badges/{badge_file(component)}" '
            f'height="20" alt="{component}">')


def cell(text: str) -> str:
    """表のセルに入れる。改行と「|」で表が壊れないようにする。"""
    return text.strip().replace("|", "\\|").replace("\r\n", "\n").replace("\n", "<br>")


def code(text: str) -> str:
    """表のセルの中のコード。「`」や改行があっても壊れないように HTML で囲む。"""
    escaped = text.strip().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    return "<code>" + escaped.replace("|", "&#124;").replace("\r\n", "\n").replace("\n", "<br>") + "</code>"


def impact_table(changes: list[dict], repo: str, ref: str, highlight: bool) -> str:
    if not changes:
        return "なし"
    bold = None
    if highlight:
        bold = next((i for i, change in enumerate(changes) if change.get("highlight")), 0)
    # GitHub は表の中の画像を列の幅まで縮めるので、何もしないとバッジが読めない大きさになる。
    # 見出しに改行できない空白を並べて、いちばん広いバッジの幅を列に持たせる（空白 1 つは 3.5px より広い）。
    widest = max(badge_width(change["component"]) for change in changes)
    spacer = "&nbsp;" * math.ceil(widest / 3.5)
    rows = [f"| コンポーネント<br>{spacer} | 種別 | 箇所 | 変更内容 |", "|---|---|---|---|"]
    for index, change in enumerate(changes):
        kind = change["kind"]
        # 絵文字と種類の間で折り返さないよう、改行できない空白でつなぐ
        mark = f"{KIND_EMOJI[kind]}‼️&nbsp;{kind}!" if change.get("breaking") else f"{KIND_EMOJI[kind]}&nbsp;{kind}"
        where = cell(change["where"])
        what = cell(change["what"])
        if change.get("breaking"):
            what += f"<br>Before: {code(change['before'])}<br>After: {code(change['after'])}"
        if index == bold:
            where = f"**{where}**"
        rows.append(f"| {badge(change['component'], repo, ref)} | {mark} | {where} | {what} |")
    return "\n".join(rows)


def user_facing(changes: dict | None) -> str:
    if not changes:
        return "なし"
    parts = [changes["summary"].strip()]
    pairs = changes.get("beforeAfter", [])
    if pairs:
        with_topic = any("topic" in pair for pair in pairs)
        rows = ["| | 今まで | これから |", "|---|---|---|"] if with_topic else ["| 今まで | これから |", "|---|---|"]
        for pair in pairs:
            cells = [cell(pair["before"]), cell(pair["after"])]
            if with_topic:
                cells.insert(0, f"**{cell(pair.get('topic', ''))}**" if pair.get("topic") else "")
            rows.append("| " + " | ".join(cells) + " |")
        parts.append("\n".join(rows))
    if "diagram" in changes:
        parts.append("```mermaid\n" + changes["diagram"].strip() + "\n```")
    return "\n\n".join(parts)


def mermaid_problems(diagram: str) -> list[str]:
    """GitHub の mermaid が読めない書き方を拾う。ラベルの中の \\" は引用符を閉じられず、\\n は改行にならない。"""
    problems = []
    if '\\"' in diagram:
        problems.append('$.userFacingChanges.diagram: ラベルの中に \\" は書けない（mermaid が読めない）。引用符は #quot; と書く')
    if "\\n" in diagram:
        problems.append("$.userFacingChanges.diagram: ラベルの改行は \\n でなく <br/> と書く")
    for number, line in enumerate(diagram.splitlines(), 1):
        if line.replace('\\"', "").count('"') % 2:
            problems.append(f"$.userFacingChanges.diagram: {number} 行目の引用符が閉じていない")
    return problems


def needs_diagram(pr: dict) -> str | None:
    """図が要るほど複雑なら、その理由。文章と表だけでは全体をつかみにくくなる目安。"""
    main = pr["impact"]["main"]
    components = {change["component"] for change in main}
    if any(change.get("breaking") for change in main):
        return "breaking の変更がある"
    if len(main) >= DIAGRAM_FROM_CHANGES:
        return f"メインの変更が {len(main)} 行ある"
    if len(components) >= DIAGRAM_FROM_COMPONENTS:
        return f"メインの変更が {len(components)} コンポーネントにまたがる"
    return None


def ticket_link(ticket: dict) -> str:
    return f"[{ticket['id']}]({ticket['url']})"


def body_core(pr: dict, repo: str, badge_ref: str) -> str:
    """header から「詳細」まで。footer は入れない。"""
    main_ticket, *others = pr["tickets"]
    parts = []
    if pr.get("header", "").strip():
        parts.append(pr["header"].strip())
    parts += ["## チケット", ticket_link(main_ticket)]
    if others:
        lines = []
        for ticket in others:
            relation = "この PR で対応する" if ticket.get("handled", True) else "関係するだけ"
            note = f"{ticket['note'].strip()}。" if ticket.get("note", "").strip() else ""
            lines.append(f"- {ticket_link(ticket)}（{note}{relation}）")
        parts.append("<details>\n\n<summary>関連</summary>\n\n" + "\n".join(lines) + "\n\n</details>")
    related = pr.get("relatedPullRequests", [])
    if related:
        rows = ["| PR | 関係性 |", "|---|---|"]
        rows += [f"| [#{r['number']}](https://github.com/{repo}/pull/{r['number']}) | {cell(r['relation'])} |"
                 for r in related]
        parts += ["## 関連 PR", "\n".join(rows)]
    parts += [
        "## 影響範囲",
        "### メインの変更",
        impact_table(pr["impact"]["main"], repo, badge_ref, highlight=True),
        "### 軽微な変更",
        impact_table(pr["impact"]["minor"], repo, badge_ref, highlight=False),
        "## テスト・動作確認",
        "\n".join(f"- {item.strip()}" for item in pr["verification"]),
        "## ユーザ目線での変化 詳細",
        user_facing(pr.get("userFacingChanges")),
    ]
    if pr.get("details", "").strip():
        parts += ["## 詳細", pr["details"].strip()]
    return "\n\n".join(parts) + "\n"


def render_body(pr: dict, repo: str, badge_ref: str) -> str:
    core = body_core(pr, repo, badge_ref)
    footer = pr.get("footer", "").strip()
    return f"{core}\n{footer}\n" if footer else core


# ---------------------------------------------------------------- git と gh


def run(*args: str, stdin: str | None = None, check: bool = True) -> subprocess.CompletedProcess:
    result = subprocess.run(args, input=stdin, capture_output=True, text=True, encoding="utf-8")
    if check and result.returncode != 0:
        raise Problem(f"`{' '.join(args)}` が失敗した:\n{(result.stderr or result.stdout).strip()}")
    return result


def git(*args: str, **kwargs) -> str:
    return run("git", *args, **kwargs).stdout.strip()


def gh_api(method: str, path: str, payload: dict | None = None, accept: str | None = None,
           check: bool = True) -> subprocess.CompletedProcess:
    args = ["gh", "api", "-X", method, path]
    if accept:
        args += ["-H", f"Accept: {accept}"]
    if payload is not None:
        args += ["--input", "-"]
    return run(*args, stdin=None if payload is None else json.dumps(payload), check=check)


def repo_name() -> str:
    name = os.environ.get("GH_REPO") or os.environ.get("GITHUB_REPOSITORY")
    if name:
        return name
    url = git("remote", "get-url", "origin")
    match = re.search(r"github\.com[:/]+([^/]+/[^/]+?)(\.git)?/?$", url)
    if not match:
        raise Problem(f"origin（{url}）から GitHub のリポジトリが分からない。GH_REPO に owner/name を入れてください")
    return match.group(1)


def current_branch(base: str) -> str:
    branch = git("rev-parse", "--abbrev-ref", "HEAD")
    if branch == "HEAD":
        raise Problem("ブランチの上にいない（detached HEAD）。ブランチを切ってから実行してください")
    if branch == base:
        raise Problem(f"今いるのはマージ先の {base}。作業用のブランチを切ってから実行してください")
    return branch


def commit_if_dirty(pr: dict, dry_run: bool) -> str:
    changed = git("status", "--porcelain")
    if not changed:
        return "コミットしていない変更は無い"
    if "commit" not in pr:
        raise Problem("コミットしていない変更がある。JSON の commit.message にメッセージを書くか、先にコミットしてください:\n" + changed)
    count = len(changed.splitlines())
    if dry_run:
        return f"{count} 個のファイルをコミットする（dry-run なのでしていない）"
    git("add", "-A")
    secrets = [path for path in git("diff", "--cached", "--name-only").splitlines() if SECRET_PATHS.search(path)]
    if secrets:
        git("reset", "-q")
        raise Problem("認証情報らしいファイルがコミットに入るところだった（取り消した）。.gitignore に入れるか、消してください:\n"
                      + "\n".join(f"  - {path}" for path in secrets))
    git("commit", "-q", "-F", "-", stdin=pr["commit"]["message"].strip() + "\n")
    return f"{count} 個のファイルをコミットした（{git('rev-parse', '--short', 'HEAD')}）"


def review_warnings(base: str) -> list[str]:
    """レビューしにくい大きさを知らせる。base が手元に無ければ何も言わない。"""
    upstream = f"origin/{base}"
    if run("git", "rev-parse", "--verify", "-q", upstream, check=False).returncode != 0:
        return []
    warnings = []
    log = git("log", "--no-merges", "--format=%x00%h %s", "--shortstat", f"{upstream}..HEAD")
    commits = [entry for entry in log.split("\x00") if entry.strip()]
    if len(commits) > MAX_COMMITS:
        warnings.append(f"コミットが {len(commits)} 個ある（目安は {MAX_COMMITS} 個まで）")
    for entry in commits:
        subject, _, stat = entry.strip().partition("\n")
        lines = sum(int(n) for n in re.findall(r"(\d+) (?:insertion|deletion)", stat))
        if lines > MAX_LINES_PER_COMMIT:
            warnings.append(f"1 コミットで {lines} 行変わっている（目安は {MAX_LINES_PER_COMMIT} 行まで）: {subject}")
    return warnings


def push(branch: str, sleep=time.sleep) -> None:
    for wait in [*PUSH_RETRY_WAITS, None]:
        result = run("git", "push", "-u", "origin", branch, check=False)
        if result.returncode == 0:
            return
        message = (result.stderr or result.stdout).strip()
        # 断られた push（リモートが先に進んでいる・権限が無い）は、やり直しても同じなのですぐ止める
        if wait is None or re.search(r"\[(remote )?rejected\]|non-fast-forward|Permission|denied|403", message):
            raise Problem(f"push できなかった:\n{message}")
        sleep(wait)


def impact_components(pr: dict) -> set[str]:
    """影響範囲（メインの変更・軽微な変更）に出てくるコンポーネント。バッジを使うものだけ。"""
    return {change["component"] for group in ("main", "minor") for change in pr["impact"][group]}


def badge_ref(base: str, components: set[str]) -> str:
    """バッジを読む先。使うバッジがマージ先に全部あればそのブランチ、1 つでも無ければ今のコミット（この PR で足すとき）。"""
    for component in sorted(components) or ["docs"]:
        probe = f"origin/{base}:.github/badges/{badge_file(component)}"
        if run("git", "cat-file", "-e", probe, check=False).returncode != 0:
            # 40 桁の SHA を含む URL は書き込みの途中で壊されることがあるので、10 桁に縮める
            return git("rev-parse", "--short=10", "HEAD")
    return base


def body_problems(pr: dict, repo: str, ref: str, saved: str | None) -> tuple[list[str], list[str]]:
    """GitHub に入った本文を、送った本文と比べる。（直すこと, 知らせるだけのこと）を返す。

    footer は実行環境が書き換えることがある（生成元の行を自分の形にする）ので、食い違っても知らせるだけ。
    """
    core = body_core(pr, repo, ref).strip()
    got = (saved or "").replace("\r\n", "\n").strip()
    if got == render_body(pr, repo, ref).strip():
        return [], []
    if got.startswith(core):
        return [], ["本文の末尾（footer）が書き換えられた:\n" + indent(got[len(core):].strip() or "（消えた）")]
    sent_lines, got_lines = core.splitlines(), got.splitlines()
    changed = [f"送った: {a}\n入った: {b}" for a, b in zip(sent_lines, got_lines) if a != b][:3]
    if not changed:
        changed = [f"{len(sent_lines)} 行送ったが {len(got_lines)} 行しか入っていない"]
    return ["GitHub に入った本文が、送った本文と違う（書き込みの途中で書き換えられた）:\n" + indent("\n".join(changed))], []


def indent(text: str) -> str:
    return "\n".join(f"      {line}" for line in text.splitlines())


def find_open_pr(repo: str, branch: str) -> dict | None:
    owner = repo.split("/")[0]
    found = json.loads(gh_api("GET", f"repos/{repo}/pulls?state=open&head={quote(f'{owner}:{branch}')}").stdout)
    return found[0] if found else None


def sync_impact_labels(repo: str, number: int, wanted: list[str], labels: dict[str, dict]) -> str:
    issue = f"repos/{repo}/issues/{number}/labels"
    current = [label["name"] for label in json.loads(gh_api("GET", issue).stdout)]
    added = [name for name in wanted if name not in current]
    removed = [name for name in current if name.startswith(IMPACT_PREFIX) and name not in wanted]
    if added:
        # 無い名前を付けると灰色のラベルが勝手にできるので、先に labels.json の色と説明で作っておく
        existing = {label["name"] for label in json.loads(gh_api("GET", f"repos/{repo}/labels?per_page=100").stdout)}
        for name in added:
            if name not in existing:
                label = labels[name]
                gh_api("POST", f"repos/{repo}/labels",
                       {"name": name, "color": label["color"], "description": label["description"]})
        gh_api("POST", issue, {"labels": added})
    for name in removed:
        gh_api("DELETE", f"{issue}/{quote(name, safe='')}")
    if not added and not removed:
        return f"そのまま（{', '.join(wanted) or 'なし'}）"
    return " / ".join(part for part in [
        f"付けた: {', '.join(added)}" if added else "",
        f"外した: {', '.join(removed)}" if removed else "",
    ] if part)


def image_count(markdown: str) -> int:
    """本文に書いた画像の数。コードとして書いた <img>（説明の中の例）は数えない。"""
    without_code = re.sub(r"```.*?```|``.*?``|`[^`\n]*`", "", markdown, flags=re.DOTALL)
    return len(re.findall(r"<img\b", without_code))


def rendered_image_count(repo: str, number: int) -> int:
    html = json.loads(gh_api("GET", f"repos/{repo}/pulls/{number}",
                             accept="application/vnd.github.full+json").stdout).get("body_html") or ""
    return len(re.findall(r"<img\b", html))


def needs_ide_plugin_check(base: str) -> bool:
    """IDE プラグインを変えた PR か。PR の CI（ci.yml）は IDE プラグインを見ないので、手で起動する。文書と画像だけなら要らない。"""
    changed = run("git", "diff", "--name-only", f"origin/{base}...HEAD", check=False).stdout.splitlines()
    return any(path == IDE_PLUGIN_CHECK or
               (path.startswith("katachi-intellij-plugin/") and not path.endswith((".md", ".png")))
               for path in changed)


def next_steps(pr: dict, repo: str, number: int, url: str, ide_plugin_branch: str | None = None) -> str:
    """script にできない続きを、順番つきで出す。Notion は MCP のツールでしか触れないので agent がやる。"""
    owner, name = repo.split("/")
    steps = []
    for ticket in pr["tickets"]:
        if ticket.get("handled", True):
            properties = json.dumps({"PR": url, "ステータス": "人間:レビュー中", "Next": ""}, ensure_ascii=False)
            steps.append(f"{ticket['id']} の Notion を更新する: notion-update-page を "
                         f"page_id={ticket['url']} command=update_properties properties={properties} で呼ぶ"
                         "（ステータスは本文の更新と別の呼び出しにする）")
    steps.append(f"チケットの本文の「# Pull request」に {url} を書く（notion-update-page の update_content）")
    steps.append(f"PR の activity を購読する: subscribe_pr_activity を owner={owner} repo={name} pullNumber={number} で呼ぶ")
    steps.append(f"CI が終わるまで見届ける（落ちたら、ログを開く前に `python3 .github/scripts/ci_failure_summary.py show --pr {number}` で"
                 "落ちた理由を読む。直したら、もう一度 `pr.py open` を実行する）")
    if ide_plugin_branch:
        workflow = Path(IDE_PLUGIN_CHECK).name
        steps.append("IDE プラグインを変えたので、マージの前に IDE plugin check（テスト・verifyPreview・verifyPlugin）を回して見届ける。"
                     "PR では自動で走らない: "
                     f"`gh api -X POST repos/{repo}/actions/workflows/{workflow}/dispatches -f ref={ide_plugin_branch}`"
                     "（落ちたら `ci_failure_summary.py show --run <run の id>`。push し直したら、もう一度回す）")
    steps.append(f"PR（{url}）を成果物として添えて報告する")
    return "\n".join(f"  {index}. {step}" for index, step in enumerate(steps, 1))


def open_pr(path: str, dry_run: bool, out=print) -> int:
    pr = load_pr(path)
    labels = load_labels()
    repo = repo_name()
    base = pr.get("base", DEFAULT_BASE)
    branch = current_branch(base)
    wanted_labels = impact_labels(pr)

    out(f"[1/7] JSON: 問題なし（{path}）")
    out(f"[2/7] コミット: {commit_if_dirty(pr, dry_run)}")
    ref = badge_ref(base, impact_components(pr))
    body = render_body(pr, repo, ref)
    for warning in review_warnings(base):
        out(f"      注意: {warning}")
    if dry_run:
        out(f"[3/7] push: origin {branch}（dry-run なのでしていない）")
        out(f"[4/7] PR: {repo} の {branch} → {base}、タイトル「{pr['title']}」")
        out(f"[6/7] ラベル: {', '.join(wanted_labels) or 'なし'}")
        out("---- 本文 ----")
        out(body)
        return 0

    push(branch)
    out(f"[3/7] push: origin {branch}")

    existing = find_open_pr(repo, branch)
    if existing is None:
        created = json.loads(gh_api("POST", f"repos/{repo}/pulls", {
            "title": pr["title"], "head": branch, "base": base, "body": body, "draft": pr.get("draft", False),
        }).stdout)
        number, url = created["number"], created["html_url"]
        out(f"[4/7] PR: 作った {url}")
    else:
        number, url = existing["number"], existing["html_url"]
        out(f"[4/7] PR: 既にあるので更新する {url}")

    # 作った直後でも全文を送り直す（作るときに本文の末尾を書き換える経路があるため）
    saved = json.loads(gh_api("PATCH", f"repos/{repo}/pulls/{number}", {"title": pr["title"], "body": body}).stdout)
    problems, notices = body_problems(pr, repo, ref, saved.get("body"))
    expected_images = image_count(body)
    images = rendered_image_count(repo, number)
    if images < expected_images:
        problems.append(f"本文の画像が {expected_images} 個のうち {images} 個しか描かれていない（img が文字として出ている）")
    out(f"[5/7] 本文: {'送った本文のまま入った' if not problems else '食い違いあり'}（画像 {images}/{expected_images}）")
    for notice in notices:
        out(f"      注意: {notice}")

    out(f"[6/7] ラベル: {sync_impact_labels(repo, number, wanted_labels, labels)}")

    assignees = pr.get("assignees", DEFAULT_ASSIGNEES)
    notes = []
    if assignees:
        gh_api("POST", f"repos/{repo}/issues/{number}/assignees", {"assignees": assignees})
        notes.append(f"assignee {', '.join(assignees)}")
    reviewers = pr.get("reviewers", assignees)
    if reviewers:
        asked = gh_api("POST", f"repos/{repo}/pulls/{number}/requested_reviewers", {"reviewers": reviewers}, check=False)
        notes.append(f"レビュー依頼 {', '.join(reviewers)}" if asked.returncode == 0
                     else "レビュー依頼は断られたので飛ばした（PR の作成者自身には頼めない）")
    out(f"[7/7] 担当: {' / '.join(notes) or 'なし'}")

    out("")
    out(f"PR: {url}")
    out("このあとやること（上から順に）:")
    out(next_steps(pr, repo, number, url, branch if needs_ide_plugin_check(base) else None))
    if problems:
        out("")
        out("直すこと:")
        for problem in problems:
            out(f"  - {problem}")
        return 1
    return 0


def main(argv: list[str]) -> int:
    try:
        match argv:
            case ["skeleton"]:
                print(json.dumps(SKELETON, ensure_ascii=False, indent=2))
            case ["check", path]:
                pr = load_pr(path)
                print(render_body(pr, repo_name(), badge_ref(pr.get("base", DEFAULT_BASE), impact_components(pr))), end="")
            case ["generate"]:
                write_generated()
            case ["generate", "--check"]:
                stale = stale_generated_files()
                for line in stale:
                    print(f"pr.py: {line}", file=sys.stderr)
                if stale:
                    print(f"pr.py: {COMPONENTS_FILE.name} を変えたら `python3 .github/scripts/pr.py generate` で作り直す", file=sys.stderr)
                    return 1
            case ["open", path]:
                return open_pr(path, dry_run=False)
            case ["open", path, "--dry-run"] | ["open", "--dry-run", path]:
                return open_pr(path, dry_run=True)
            case _:
                print(__doc__, file=sys.stderr)
                return 2
    except Problem as problem:
        print(f"pr.py: {problem}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))

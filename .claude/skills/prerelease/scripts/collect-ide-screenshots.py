#!/usr/bin/env python3
"""リリース前チェックの 10-7（ドキュメントに載せる IDE プラグインの画像を撮り直す）。

ドキュメントや README に IDE プラグインの画面を載せたいとき、そのたびに撮ると見た目が版とずれる。
そこで、載せる画像を `katachi-intellij-plugin/screenshots/` に置いて残し（一覧は同じ場所の README.md）、
リリース前に、その版の見た目で撮り直す。元の絵は 10-6（`SCREENS.md`）と同じ 2 つ。
  preview:<シナリオ名>          `renderPreview` が `build/preview/<シナリオ名>.png` に描く
  smoke:<クラス>/<画像名>        10-2 の `integrationTest` が `build/integrationTest*/**/screenshots/<画像名>.png` に撮る

  A. 表とディレクトリの食い違い（これは直す。終了コード 1）
       A-1 名前が `kebab-case` でない・同じ名前が 2 つ・元の絵の書き方が違う
       A-2 元の絵が実物（`src/preview` のシナリオ・`src/integrationTest` の画像名）に無い
       A-3 「撮った版」が `vX.Y.Z` でも `未撮影` でもない
       A-4 `未撮影` でないのに画像が無い／表に無い画像がある
  B. 材料
       B-1 画像ごとの、撮った版・大きさ・元の絵がいま build にあるか
       B-2 撮った版が今回の版でない画像（撮り直す）

`--collect` を付けると、build にある元の絵を `screenshots/<名前>.png` にコピーして、README.md の撮った版を今回の版にする。
元の絵が build に無いものは飛ばす（10-2・`renderPreview` を先に走らせる）。コピーするだけで、Gradle は使わない。

使い方（リポジトリの直下で）:
  python3 .claude/skills/prerelease/scripts/collect-ide-screenshots.py                    # 食い違いと材料を出すだけ
  python3 .claude/skills/prerelease/scripts/collect-ide-screenshots.py --collect          # build の画像を置いて、撮った版を上げる
  python3 .claude/skills/prerelease/scripts/collect-ide-screenshots.py --release-dir .local/release-v<版>   # <dir>/tmp/ide-screenshots-material.md に書く
"""
import argparse
import importlib.util
import re
import shutil
import sys
from pathlib import Path

sys.dont_write_bytecode = True

PLUGIN = "katachi-intellij-plugin"
ROLE_FILE = "architecture-test/src/test/kotlin/me/tbsten/katachi/test/architecture/library/integrations/IdePluginRole.kt"
PNG_DECLARATION = '"screenshots" / "*.png".file()'
DIR = f"{PLUGIN}/screenshots"
MANIFEST = f"{DIR}/README.md"
COLUMNS = ["名前", "元の絵", "写すもの", "撮った版"]
UNTAKEN = "未撮影"
NAME = re.compile(r"[a-z0-9]+(?:-[a-z0-9]+)*")
VERSION = re.compile(r"v\d+\.\d+\.\d+")
BIG_BYTES = 300 * 1024


def load_screens(root):
    """10-6 の `check-ide-screens.py`（シナリオ名・画像名を実物から集める関数を借りる）。"""
    path = Path(root) / ".claude" / "skills" / "prerelease" / "scripts" / "check-ide-screens.py"
    spec = importlib.util.spec_from_file_location("check_ide_screens", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def split_cells(line):
    cells, cell, in_code = [], "", False
    for ch in line.strip().strip("|"):
        if ch == "`":
            in_code = not in_code
        if ch == "|" and not in_code:
            cells.append(cell.strip())
            cell = ""
        else:
            cell += ch
    cells.append(cell.strip())
    return cells


def read_manifest(text):
    """(行の一覧, 問題)。行は COLUMNS をキーにした辞書。"""
    lines = text.splitlines()
    for i, line in enumerate(lines):
        if line.startswith("|") and split_cells(line) == COLUMNS:
            break
    else:
        return [], [f"{MANIFEST} に表の見出し行（| {' | '.join(COLUMNS)} |）が無い"]
    rows, problems = [], []
    for line in lines[i + 2:]:
        if not line.startswith("|"):
            break
        cells = split_cells(line)
        if len(cells) != len(COLUMNS):
            problems.append(f"A-1 表の行の列が {len(cells)} 個（{len(COLUMNS)} 個のはず）: {cells[0]}")
            continue
        row = dict(zip(COLUMNS, cells))
        for key in ("名前", "元の絵"):
            row[key] = row[key].strip("`")
        rows.append(row)
    return rows, problems


def parse_source(source):
    """('preview', シナリオ名) か ('smoke', クラス, 画像名)。書き方が違えば None。"""
    kind, _, rest = source.partition(":")
    if kind == "preview" and rest and "/" not in rest:
        return ("preview", rest)
    if kind == "smoke" and rest.count("/") == 1 and all(rest.split("/")):
        return ("smoke", *rest.split("/"))
    return None


def find_source(root, source):
    """build にある元の絵のパス（無ければ None）。smoke は新しいものを選ぶ。"""
    parsed = parse_source(source)
    plugin = Path(root) / PLUGIN
    if parsed is None:
        return None
    if parsed[0] == "preview":
        path = plugin / "build" / "preview" / f"{parsed[1]}.png"
        return path if path.is_file() else None
    found = sorted((p for p in (plugin / "build").glob(f"integrationTest*/**/screenshots/{parsed[2]}.png")),
                   key=lambda p: p.stat().st_mtime)
    return found[-1] if found else None


def problems_of(root, rows, screens):
    problems, seen = [], set()
    scenarios = {s.replace("$tag", "*") for s in screens.scenarios_of_code(Path(root))}
    shots = screens.shots_of_code(Path(root))
    on_disk = {p.stem for p in (Path(root) / DIR).glob("*.png")}
    for row in rows:
        name, source, version = row["名前"], row["元の絵"], row["撮った版"]
        if not NAME.fullmatch(name):
            problems.append(f"A-1 名前「{name}」は kebab-case（英小文字・数字・`-`）で書く")
        if name in seen:
            problems.append(f"A-1 名前「{name}」が 2 つある")
        seen.add(name)
        parsed = parse_source(source)
        if parsed is None:
            problems.append(f"A-1 「{name}」の元の絵「{source}」は `preview:<シナリオ名>` か `smoke:<クラス>/<画像名>` で書く")
        elif parsed[0] == "preview" and parsed[1] not in scenarios:
            problems.append(f"A-2 「{name}」の元の絵 `{source}` のシナリオが src/preview に無い")
        elif parsed[0] == "smoke" and not any(parsed[2] == s.rstrip("*") or s.endswith("*") and parsed[2].startswith(s.rstrip("*"))
                                              for s in shots.get(parsed[1], [])):
            problems.append(f"A-2 「{name}」の元の絵 `{source}` の画像が src/integrationTest に無い")
        if not re.fullmatch(VERSION.pattern + "|" + UNTAKEN, version):
            problems.append(f"A-3 「{name}」の撮った版「{version}」は `vX.Y.Z` か `{UNTAKEN}` で書く")
        elif version != UNTAKEN and name not in on_disk:
            problems.append(f"A-4 「{name}」は撮った版 {version} なのに {DIR}/{name}.png が無い")
        elif version == UNTAKEN and name in on_disk:
            problems.append(f"A-4 「{name}」の画像があるのに撮った版が `{UNTAKEN}`（--collect で上げる）")
    problems += [f"A-4 {DIR}/{stem}.png が表（{MANIFEST}）に無い" for stem in sorted(on_disk - seen)]
    role = Path(root) / ROLE_FILE
    if on_disk and role.is_file() and PNG_DECLARATION not in role.read_text(encoding="utf-8"):
        problems.append(f"A-5 画像があるのに {ROLE_FILE} の `screenshots` に `{PNG_DECLARATION}` が無い"
                        "（最初の画像と一緒に足す。画像が 1 枚も無いうちに足すと RoleCoverageSpec が落ちる）")
    return problems


def current_version(root):
    toml = (Path(root) / "gradle" / "libs.versions.toml").read_text(encoding="utf-8")
    m = re.search(r'^katachiIntellij\s*=\s*"([^"]+)"', toml, re.M)
    return m.group(1) if m else "?"


def collect(root, rows, version):
    """build の元の絵を置く。返り値は (置いた名前, build に無くて飛ばした名前)。"""
    put, skipped = [], []
    for row in rows:
        src = find_source(root, row["元の絵"])
        if src is None:
            skipped.append(row["名前"])
            continue
        shutil.copyfile(src, Path(root) / DIR / f"{row['名前']}.png")
        row["撮った版"] = f"v{version}"
        put.append(row["名前"])
    return put, skipped


def rewrite_versions(text, rows):
    """表の「撮った版」だけを書き換える（ほかの文面は触らない）。"""
    versions = {r["名前"]: r["撮った版"] for r in rows}
    out = []
    for line in text.splitlines():
        cells = split_cells(line) if line.startswith("|") else []
        if len(cells) == len(COLUMNS) and cells[0].strip("`") in versions and cells != COLUMNS:
            cells[3] = versions[cells[0].strip("`")]
            line = "| " + " | ".join(cells) + " |"
        out.append(line)
    return "\n".join(out) + "\n"


def render(root, rows, problems, version, collected=None):
    want = f"v{version}"
    L = [f"# ドキュメント用の IDE 画像の材料（今回の版 {version}）", ""]
    if collected is not None:
        put, skipped = collected
        L += [f"## 撮り直した結果", "", f"- 置いた: {len(put)} 枚（{'・'.join(put) or 'なし'}）",
              f"- build に元の絵が無くて飛ばした: {len(skipped)} 枚（{'・'.join(skipped) or 'なし'}）。"
              "10-2（`run-ide-plugin-e2e.py`）と `renderPreview` を先に走らせる", ""]
    L += ["## A. 表とディレクトリの食い違い（直す）", ""]
    L += [f"- {m}" for m in problems] or ["- なし"]
    L += ["", "## B-1. 画像ごと", "", "| 名前 | 元の絵 | 撮った版 | 大きさ | 元の絵が build に |", "|---|---|---|---|---|"]
    for row in rows:
        png = Path(root) / DIR / f"{row['名前']}.png"
        size = f"{png.stat().st_size // 1024} KB" + (" **（大きい）**" if png.stat().st_size > BIG_BYTES else "") if png.is_file() else "—"
        has = "ある" if find_source(root, row["元の絵"]) else "無い"
        L.append(f"| {row['名前']} | `{row['元の絵']}` | {row['撮った版']} | {size} | {has} |")
    old = [r["名前"] for r in rows if r["撮った版"] != want]
    L += ["", f"## B-2. 撮った版が {want} でない画像", ""]
    L += [f"- {'・'.join(old)}（{len(old)} 枚。`--collect` で撮り直す）"] if old else ["- なし"]
    return "\n".join(L) + "\n"


def check(root, do_collect=False):
    root = Path(root)
    text = (root / MANIFEST).read_text(encoding="utf-8") if (root / MANIFEST).exists() else ""
    rows, problems = read_manifest(text)
    screens = load_screens(root)
    version = current_version(root)
    collected = None
    if do_collect and rows:
        collected = collect(root, rows, version)
        (root / MANIFEST).write_text(rewrite_versions(text, rows), encoding="utf-8")
    problems += problems_of(root, rows, screens)
    return {"text": render(root, rows, problems, version, collected), "problems": problems, "rows": rows, "collected": collected}


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--collect", action="store_true", help="build の元の絵を screenshots/ に置き、撮った版を今回の版にする")
    ap.add_argument("--release-dir", help="<dir>/tmp/ide-screenshots-material.md に書く（無ければ標準出力）")
    a = ap.parse_args()
    import subprocess
    root = Path(subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True).stdout.strip() or ".")
    out = check(root, a.collect)
    if a.release_dir:
        path = Path(a.release_dir) / "tmp" / "ide-screenshots-material.md"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(out["text"], encoding="utf-8")
        print(f"書きました: {path}")
        untaken = sum(1 for r in out["rows"] if r["撮った版"] == UNTAKEN)
        print(f"A（直す）{len(out['problems'])} 件 / 画像 {len(out['rows'])} 枚 / 未撮影 {untaken} 枚")
    else:
        print(out["text"])
    sys.exit(1 if out["problems"] else 0)


if __name__ == "__main__":
    main()

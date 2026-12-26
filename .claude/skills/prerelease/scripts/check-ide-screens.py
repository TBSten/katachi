#!/usr/bin/env python3
"""リリース前チェックの 10-6（IDE プラグインの画面の網羅率）の材料を出す。

IDE プラグインの画面は、見せ方が 2 つある。
  - preview: `renderPreview` が Compose の画面（ツールウィンドウ・生成ダイアログ）を PNG に描く（`src/preview` のシナリオ）
  - smoke  : 実 IDE を起動する `integrationTest` が撮るスクリーンショット（`bridge.shot(…, "<名前>")`）
どちらにも載っていない画面は、直しても誰も絵では見ない。機能を足しても画面の絵を足し忘れたことはどこにも出ないので、
`katachi-intellij-plugin/SCREENS.md` に「どの画面を・どの絵で見ているか」を書き、このスクリプトが表と実物を突き合わせる。

  A. 表と実物の食い違い（これは直す。終了コード 1）
       A-1 plugin.xml・katachi-mcp.xml・DialogWrapper・通知の入口が、表（画面の表か「画面に出ない入口」）に無い
       A-2 表の入口の名前が、コードにもう無い
       A-3 表の `preview:` のシナリオ名がどのシナリオにも当たらない／どの行にも載っていないシナリオがある
       A-4 表の `smoke:` のクラス・画像名が実物に無い／どの行にも載っていない画像がある
       A-5 `なし`（撮らない）に理由が無い・`未撮影` にメモが無い・見せ方が書かれていない
       A-6 「確認した版」が `vX.Y.Z` でも `未確認` でもない・コードのパスが無い
  B. 網羅率（材料。判断は人とオーケストレータ）
       B-1 行ごとの見せ方の数（preview・smoke・未撮影・撮らない）
       B-2 基準（直前のタグ）からコードが変わった行と、その見せ方
       B-3 「確認した版」が今回の版でない行
       B-4 10-2 が今回撮った画像（build/integrationTest*/**/screenshots）に、表が頼る smoke の画像があるか

見せ方の書き方（表の「見せ方」列、`・` 区切り）:
  `preview:<シナリオ名>`            `*` が使える（`empty-*`）。シナリオ名は src/preview のシナリオの第 1 引数
  `smoke:<クラス>/<画像名の先頭>`   例 `GutterSmokeTest/2-service-gutter-menu`。画像名は `*` なしの先頭一致
  `未撮影`                          絵が無い。「理由・メモ」に、撮る方法か撮れない事情を書く
  `なし`                            撮らないと決めた。「理由・メモ」に理由を書く

使い方（リポジトリの直下で）:
  python3 .claude/skills/prerelease/scripts/check-ide-screens.py                                   # 標準出力に出すだけ
  python3 .claude/skills/prerelease/scripts/check-ide-screens.py --release-dir .local/release-v<版>  # <dir>/tmp/ide-screens-material.md に書く
  python3 .claude/skills/prerelease/scripts/check-ide-screens.py --base v0.5.0                      # 基準を指定する
Gradle を使わず数秒で終わるので、ほかの手順と重ねてよい。
"""
import argparse
import fnmatch
import re
import subprocess
import sys
from pathlib import Path

sys.dont_write_bytecode = True

PLUGIN = "katachi-intellij-plugin"
TABLE = f"{PLUGIN}/SCREENS.md"
PLUGIN_XMLS = (f"{PLUGIN}/src/main/resources/META-INF/plugin.xml", f"{PLUGIN}/src/main/resources/META-INF/katachi-mcp.xml")
MAIN_SRC = f"{PLUGIN}/src/main/kotlin"
PREVIEW_SRC = f"{PLUGIN}/src/preview/kotlin"
SMOKE_SRC = f"{PLUGIN}/src/integrationTest/kotlin"
SCREEN_COLUMNS = ["入口", "画面・状態", "コード", "見せ方", "理由・メモ", "確認した版"]
SKIP_COLUMNS = ["入口", "理由"]
VERSION = re.compile(r"v\d+\.\d+\.\d+")

# plugin.xml で「この名前が実装」を指す属性
XML_CLASS_ATTRS = ("implementation", "implementationClass", "factoryClass", "class", "instance")
SCENARIO = re.compile(r'\b(?:Dialog)?Scenario\(\s*"([^"]+)"')
# bridge.shot(dir, "name")・bridge.shotsAfterGutter(dir, "name")・probe.screenshot(shots.resolve("name.png"))・screenshotDialog(….resolve("name.png").toString())
SHOT = re.compile(r'\bshot\w*\(\s*[^,()]+(?:\([^()]*\))?\s*,\s*"([^"]+)"')
SHOT_FILE = re.compile(r'\.resolve\("([^"/]+)\.png"\)')


def git(root, *args):
    return subprocess.run(["git", *args], cwd=root, capture_output=True, text=True).stdout


def split_row(line):
    """`|` で割る。`\\|` はセルの中の `|`。"""
    cells = [c.replace("\\|", "|").strip() for c in re.split(r"(?<!\\)\|", line.strip())]
    return cells[1:-1] if line.strip().startswith("|") else cells


def table_after(text, heading, columns):
    """`## <heading>` の下の最初の表。(行の dict の一覧, 問題の一覧)。"""
    m = re.search(rf"^##\s+{re.escape(heading)}[^\n]*\n(.*?)(?=^##\s|\Z)", text, re.S | re.M)
    if not m:
        return [], [f"{TABLE} に「## {heading}」の節が無い"]
    lines = [l for l in m.group(1).splitlines() if l.strip().startswith("|")]
    if len(lines) < 2:
        return [], [f"「## {heading}」に表が無い"]
    if split_row(lines[0]) != columns:
        return [], [f"「## {heading}」の表の列が {columns} でない（{split_row(lines[0])}）"]
    rows, problems = [], []
    for l in lines[2:]:
        cells = split_row(l)
        if len(cells) != len(columns):
            problems.append(f"「## {heading}」の行の列数が {len(columns)} でない: {l[:60]}")
            continue
        rows.append(dict(zip(columns, cells)))
    return rows, problems


def backticked(cell):
    return re.findall(r"`([^`]+)`", cell)


def entries_of_code(root):
    """コードの側の入口: {名前: 出どころ}。"""
    found = {}
    for xml in PLUGIN_XMLS:
        text = (root / xml).read_text(encoding="utf-8")
        text = re.sub(r"<!--.*?-->", "", text, flags=re.S)
        for attr in XML_CLASS_ATTRS:
            for v in re.findall(rf'\b{attr}="([\w.]+)"', text):
                found[v.rsplit(".", 1)[-1]] = Path(xml).name
    for p in sorted((root / MAIN_SRC).rglob("*.kt")):
        rel = p.relative_to(root).as_posix()
        if "/ide/debug/" in rel:
            continue
        text = p.read_text(encoding="utf-8")
        for m in re.finditer(r"\bclass\s+(\w+)\s*\([^)]*\)\s*:\s*DialogWrapper\(", text, re.S):
            found[m.group(1)] = "DialogWrapper"
        if p.name == "KatachiNotifications.kt":
            found["KatachiNotifications"] = "通知（balloon）"
    return found


def scenarios_of_code(root):
    names = []
    for p in sorted((root / PREVIEW_SRC).rglob("*.kt")):
        names += SCENARIO.findall(p.read_text(encoding="utf-8"))
    return names


def shots_of_code(root):
    """{クラス名: [画像名]}。`${…}` は `*` にする。"""
    shots = {}
    for p in sorted((root / SMOKE_SRC).rglob("*.kt")):
        text = p.read_text(encoding="utf-8")
        if "@Test" not in text:  # SmokeBridge など、画像を撮る道具の側は数えない
            continue
        names = [re.sub(r"\$\{[^}]*\}|\$\w+", "*", n) for n in SHOT.findall(text) + SHOT_FILE.findall(text)]
        if names:
            shots[p.stem] = sorted(set(names))
    return shots


def parse_token(token):
    token = token.strip().strip("`").strip()
    m = re.fullmatch(r"(preview|smoke):(.+)", token)
    return (m.group(1), m.group(2).strip()) if m else (token, "")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--base", help="基準（既定は最新の vX.Y.Z タグ）")
    ap.add_argument("--release-dir", help="<dir>/tmp/ide-screens-material.md に書く（無ければ標準出力）")
    a = ap.parse_args()
    root = Path(git(Path.cwd(), "rev-parse", "--show-toplevel").strip() or ".")
    out = check(root, a.base)
    if a.release_dir:
        path = Path(a.release_dir) / "tmp" / "ide-screens-material.md"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(out["text"], encoding="utf-8")
        print(f"書きました: {path}")
        print(f"A（直す）{len(out['problems'])} 件 / 行 {out['rows']} 件 / 絵あり {out['covered']} 件 / 未撮影 {out['gaps']} 件")
    else:
        print(out["text"])
    sys.exit(1 if out["problems"] else 0)


def current_version(root):
    toml = (root / "gradle" / "libs.versions.toml").read_text(encoding="utf-8")
    m = re.search(r'^katachiIntellij\s*=\s*"([^"]+)"', toml, re.M)
    return m.group(1) if m else "?"


def latest_tag(root):
    tags = [t for t in git(root, "tag", "-l", "v*").split() if re.fullmatch(r"v\d+\.\d+\.\d+", t)]
    return max(tags, key=lambda t: tuple(int(x) for x in t[1:].split("."))) if tags else None


def check(root, base=None):
    root = Path(root)
    problems = []
    text = (root / TABLE).read_text(encoding="utf-8") if (root / TABLE).exists() else ""
    if not text:
        problems.append(f"{TABLE} が無い")
    rows, p1 = table_after(text, "画面の一覧", SCREEN_COLUMNS)
    skips, p2 = table_after(text, "画面に出ない入口", SKIP_COLUMNS)
    problems += p1 + p2

    code_entries = entries_of_code(root)
    scenarios = scenarios_of_code(root)
    shots = shots_of_code(root)

    # A-1・A-2 入口
    table_entries = {}
    for r in rows:
        for e in backticked(r["入口"]):
            table_entries[e] = "画面の一覧"
    for r in skips:
        if not r["理由"]:
            problems.append(f"A-5 「画面に出ない入口」の `{r['入口']}` に理由が無い")
        for e in backticked(r["入口"]):
            table_entries[e] = "画面に出ない入口"
    for name, src in sorted(code_entries.items()):
        if name not in table_entries:
            problems.append(f"A-1 入口 `{name}`（{src}）が {TABLE} に無い。画面の一覧に行を足すか、画面に出ないなら「画面に出ない入口」へ")
    code_text = "\n".join(
        p.read_text(encoding="utf-8") for p in (root / MAIN_SRC).rglob("*.kt")
    ) + "\n".join((root / x).read_text(encoding="utf-8") for x in PLUGIN_XMLS)
    for name in sorted(table_entries):
        if name not in code_entries and not re.search(rf"\b{re.escape(name)}\b", code_text):
            problems.append(f"A-2 {TABLE} の入口 `{name}` がコードに無い（消えた・改名した）")

    # 行ごと
    used_scenarios, used_shots = set(), set()
    version = current_version(root)
    stats = []
    for r in rows:
        label = f"`{backticked(r['入口'])[0] if backticked(r['入口']) else r['入口']}` {r['画面・状態']}"
        tokens = [parse_token(t) for t in re.split(r"・", r["見せ方"]) if t.strip()]
        if not tokens:
            problems.append(f"A-5 {label}: 見せ方が書かれていない")
        kinds = {"preview": 0, "smoke": 0}
        for kind, value in tokens:
            if kind == "preview":
                hit = [s for s in scenarios if fnmatch.fnmatchcase(s, value)]
                if not hit:
                    problems.append(f"A-3 {label}: `preview:{value}` に当たるシナリオが無い")
                used_scenarios.update(hit)
                kinds["preview"] += bool(hit)
            elif kind == "smoke":
                cls, _, image = value.partition("/")
                if cls not in shots:
                    problems.append(f"A-4 {label}: `smoke:{value}` のクラス {cls} が画像を撮っていない（{SMOKE_SRC}）")
                    continue
                hit = [s for s in shots[cls] if s.startswith(image.rstrip("*")) or fnmatch.fnmatchcase(s, image)]
                if not image or not hit:
                    problems.append(f"A-4 {label}: `smoke:{value}` に当たる画像が {cls} に無い（撮っている画像: {', '.join(shots[cls])}）")
                used_shots.update((cls, s) for s in hit)
                kinds["smoke"] += bool(hit)
            elif kind == "未撮影":
                if not r["理由・メモ"]:
                    problems.append(f"A-5 {label}: 未撮影 にメモ（撮る方法か事情）が無い")
            elif kind == "なし":
                if not r["理由・メモ"]:
                    problems.append(f"A-5 {label}: なし に理由が無い")
            else:
                problems.append(f"A-5 {label}: 見せ方 `{kind}` が分からない（preview:・smoke:・未撮影・なし）")
        if not (VERSION.fullmatch(r["確認した版"]) or r["確認した版"] == "未確認"):
            problems.append(f"A-6 {label}: 確認した版 `{r['確認した版']}` が vX.Y.Z でも 未確認 でもない")
        paths = backticked(r["コード"])
        if not paths:
            problems.append(f"A-6 {label}: コードのパスが無い")
        for path in paths:
            if not (root / path).exists():
                problems.append(f"A-6 {label}: コードのパス `{path}` が無い")
        state = "preview" if kinds["preview"] else "smoke" if kinds["smoke"] else \
            "未撮影" if any(k == "未撮影" for k, _ in tokens) else "なし"
        stats.append((r, state, kinds, paths))

    # A-3・A-4 載っていないもの
    for s in sorted(set(scenarios) - used_scenarios):
        problems.append(f"A-3 シナリオ `{s}` がどの行の preview: にも載っていない")
    for cls, names in sorted(shots.items()):
        for s in names:
            if (cls, s) not in used_shots:
                problems.append(f"A-4 画像 `{cls}/{s}` がどの行の smoke: にも載っていない")

    # B
    base = base or latest_tag(root)
    changed = set(git(root, "diff", "--name-only", f"{base}..HEAD").splitlines()) if base else set()
    covered = sum(1 for _, st, _, _ in stats if st in ("preview", "smoke"))
    gaps = sum(1 for _, st, _, _ in stats if st == "未撮影")
    shots_on_disk = {p.stem for p in (root / PLUGIN / "build").glob("integrationTest*/**/screenshots/*.png")} \
        if (root / PLUGIN / "build").exists() else None

    lines = [
        f"# IDE プラグインの画面の網羅率の材料（基準 {base or '（タグなし）'} → HEAD {git(root, 'rev-parse', '--short', 'HEAD').strip()}、プラグインの版 {version}）",
        "",
        "表: [SCREENS.md](../../../katachi-intellij-plugin/SCREENS.md) と実物を突き合わせた。判断（撮るか・撮らないか）は人とオーケストレータ。",
        "",
        "## A. 表と実物の食い違い（直す）",
        "",
    ]
    lines += [f"- {p}" for p in problems] or ["- なし"]
    lines += ["", "## B-1. 網羅率", "", f"- 画面の行 {len(rows)} 件のうち、絵がある {covered} 件（preview {sum(1 for _, s, _, _ in stats if s == 'preview')} 件・"
              f"smoke だけ {sum(1 for _, s, _, _ in stats if s == 'smoke')} 件）、未撮影 {gaps} 件、撮らないと決めた {sum(1 for _, s, _, _ in stats if s == 'なし')} 件",
              f"- preview のシナリオ {len(scenarios)} 本（{', '.join(sorted({s.split('-')[0] for s in scenarios}))} …）。"
              f"smoke の画像 {sum(len(v) for v in shots.values())} 枚（{len(shots)} クラス）",
              "", "| 入口 | 画面・状態 | 見せ方 | 確認した版 |", "|---|---|---|---|"]
    for r, st, _, _ in stats:
        lines.append(f"| {r['入口']} | {r['画面・状態']} | {r['見せ方']} | {r['確認した版']} |")

    lines += ["", f"## B-2. 基準 {base or '?'} からコードが変わった行", ""]
    hit = []
    for r, st, _, paths in stats:
        files = sorted(f for f in changed if any(f == p or f.startswith(p.rstrip("/") + "/") for p in paths))
        if files:
            hit.append((r, st, files))
    if not base:
        lines.append("- 基準のタグが無い（`git fetch --unshallow --tags origin`、または `--base`）")
    elif not hit:
        lines.append("- なし")
    for r, st, files in hit:
        warn = " ← **絵が無いのに変わった**" if st in ("未撮影", "なし") else ""
        lines.append(f"- `{backticked(r['入口'])[0] if backticked(r['入口']) else r['入口']}` {r['画面・状態']}（{st}、{len(files)} ファイル: {', '.join(Path(f).name for f in files[:4])}{' …' if len(files) > 4 else ''}）{warn}")

    lines += ["", f"## B-3. 確認した版が v{version} でない行", ""]
    old = [r for r, _, _, _ in stats if r["確認した版"] != f"v{version}"]
    lines += [f"- `{backticked(r['入口'])[0] if backticked(r['入口']) else r['入口']}` {r['画面・状態']}（{r['確認した版']}）" for r in old] or ["- なし"]

    lines += ["", "## B-4. 10-2 が今回撮った画像", ""]
    if shots_on_disk is None:
        lines.append(f"- {PLUGIN}/build が無い（10-2 をまだ走らせていない）。画像の突き合わせは飛ばした")
    else:
        miss = []
        for r, _, _, _ in stats:
            for kind, value in (parse_token(t) for t in r["見せ方"].split("・")):
                if kind == "smoke":
                    image = value.partition("/")[2].rstrip("*")
                    if image and not any(s.startswith(image) for s in shots_on_disk):
                        miss.append(f"- `{value}`（{r['画面・状態']}）")
        lines += miss or ["- 表が頼る smoke の画像は、全部 build/integrationTest*/**/screenshots に出ていた（名前だけの照合。クラスは見ない）"]
    return {"text": "\n".join(lines) + "\n", "problems": problems, "rows": len(rows), "covered": covered, "gaps": gaps}


if __name__ == "__main__":
    main()

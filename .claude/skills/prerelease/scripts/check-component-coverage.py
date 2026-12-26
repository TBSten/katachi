#!/usr/bin/env python3
"""リリース前チェックの 16（影響コンポーネントごとの検証の網羅）の材料を出す。

機能を足しても、それを確かめるテスト・サンプル・絵・ベンチ・探索を足し忘れたことは、どこにも出ない。
手段ごとの点検（8 のテスト、10-6 の画面の絵、12 の benchmark、13 の探索、15 のサンプル）は別々の物差しで、
コンポーネントを横に並べて見る場所が無かった。このスクリプトは、`component-coverage.md` の表（コンポーネントごとの
テスト・サンプル・見本・探索）と `benchmark/README.md` の対応表（ベンチ）を、基準（直前のタグ）からの変更と突き合わせる。

  A. 表と実物の食い違い（これは直す。終了コード 1）
       A-1 `.github/labels.json` の `影響:<コンポーネント>` に行が無い・ラベルに無い行・同じ行が 2 つ
       A-2 欄が `` `パス` ``・`なし: 理由`・`未整備: メモ` のどれでもない／理由・メモが空
       A-3 欄に書いたパス・チャーターが実在しない
       A-4 「確認した版」が `vX.Y.Z` でも `未確認` でもない
  B. 基準からの変更と、揃っているか（材料。判断はオーケストレータ）
       B-1 コンポーネント × 手段の一覧と、行ごとの判定
       B-2 変わったコンポーネントごとの、主な変更（コミットの題）と、要確認の中身
       B-3 変わったかに関わらず残っている穴（`未整備`）
       B-4 どのコンポーネントの場所にも入らない変更
  手段ごとの詳細は 8（テスト）・10-6（IDE の画面）・12（ベンチ）・13（探索）・15（サンプル）が見る。ここは入口の一覧。

コンポーネントの場所（変更を数えるパス）は `benchmark/README.md` の対応表の「場所」列を使う（CI の check が実物と合わせている）。
Gradle を使わず数秒で終わるので、ほかの手順と重ねてよい。

使い方（リポジトリの直下で）:
  python3 .claude/skills/prerelease/scripts/check-component-coverage.py                                   # 標準出力に出すだけ
  python3 .claude/skills/prerelease/scripts/check-component-coverage.py --release-dir .local/release-v<版>  # <dir>/tmp/component-coverage-material.md に書く
  python3 .claude/skills/prerelease/scripts/check-component-coverage.py --base v0.5.0                     # 基準を指定する
"""
import argparse
import fnmatch
import importlib.util
import re
import subprocess
import sys
from pathlib import Path

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "check-docs-against-impl" / "scripts"))

TABLE = ".claude/skills/prerelease/component-coverage.md"
CHARTERS = ".claude/skills/prerelease/references/exploratory"
COLUMNS = ["コンポーネント", "テスト", "サンプル", "見本", "探索", "確認した版"]
MEANS = ["テスト", "サンプル", "見本", "探索"]
UNREVIEWED = "未確認"
VERSION = re.compile(r"v\d+\.\d+\.\d+")
SUBJECTS_PER_COMPONENT = 8
# サンプルの「書いたもの」ではなく、定義から生成されるもの。サンプルが変わったことには数えない（`見本` の欄は数える）。
GENERATED_PARTS = {"build", ".gradle", ".kotlin", "docs", "snapshots"}


def git(root, *args):
    return subprocess.run(["git", "-C", str(root), *args], capture_output=True, text=True).stdout


def load_benchmark(root):
    """`.github/scripts/check-benchmark-coverage.py`（対応表を読む。場所の列を使う）。"""
    path = Path(root) / ".github" / "scripts" / "check-benchmark-coverage.py"
    spec = importlib.util.spec_from_file_location("benchmark_coverage", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def split_cells(line):
    """表の 1 行の欄。バッククォートの中の `|` では切らない。"""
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


def backticked(cell):
    return re.findall(r"`([^`]+)`", cell)


def parse_cell(cell):
    """(種類, 中身)。種類は paths（実在する手段）・none（要らないと決めた）・gap（足りない）・invalid。"""
    for prefix, kind in (("なし:", "none"), ("未整備:", "gap")):
        if cell.startswith(prefix):
            return kind, cell[len(prefix):].strip()
    items = backticked(cell)
    return ("paths", items) if items else ("invalid", cell)


def read_table(text):
    """(行の一覧, 問題)。行は COLUMNS をキーにした辞書。"""
    rows, problems = [], []
    lines = text.splitlines()
    for i, line in enumerate(lines):
        if line.startswith("|") and split_cells(line) == COLUMNS:
            break
    else:
        return [], [f"{TABLE} に表の見出し行（| {' | '.join(COLUMNS)} |）が無い"]
    for line in lines[i + 2:]:
        if not line.startswith("|"):
            break
        cells = split_cells(line)
        if len(cells) != len(COLUMNS):
            problems.append(f"表の行の列が {len(cells)} 個（{len(COLUMNS)} 個のはず）: {cells[0]}")
            continue
        rows.append(dict(zip(COLUMNS, cells)))
    return rows, problems


def matches(path, pattern):
    """`pattern` はファイル・ディレクトリ・`*` つきのパス。ディレクトリは配下を含む。"""
    pattern = pattern.rstrip("/")
    return path == pattern or path.startswith(pattern + "/") or fnmatch.fnmatchcase(path, pattern) \
        or fnmatch.fnmatchcase(path, pattern + "/*")


def exists(root, pattern):
    return any(True for _ in Path(root).glob(pattern)) if "*" in pattern else (Path(root) / pattern).exists()


def table_problems(root, rows, components, charters):
    problems, seen = [], set()
    for row in rows:
        name = row["コンポーネント"]
        if name in seen:
            problems.append(f"A-1 コンポーネント「{name}」の行が 2 つある")
        seen.add(name)
        if name not in components:
            problems.append(f"A-1 コンポーネント「{name}」は .github/labels.json の `影響:` に無い")
        for means in MEANS:
            kind, value = parse_cell(row[means])
            if kind == "invalid":
                problems.append(f"A-2 「{name}」の {means} が `パス`・`なし: 理由`・`未整備: メモ` のどれでもない")
            elif kind in ("none", "gap") and not value:
                problems.append(f"A-2 「{name}」の {means} に {'理由' if kind == 'none' else 'メモ'}が無い")
            elif kind == "paths" and means == "探索":
                problems += [f"A-3 「{name}」の探索 `{c}` のチャーターが {CHARTERS}/ に無い" for c in value if c not in charters]
            elif kind == "paths":
                problems += [f"A-3 「{name}」の {means} `{p}` が無い" for p in value if not exists(root, p)]
        if not re.fullmatch(VERSION.pattern + "|" + UNREVIEWED, row["確認した版"]):
            problems.append(f"A-4 「{name}」の確認した版「{row['確認した版']}」は `vX.Y.Z` か `{UNREVIEWED}` で書く")
    problems += [f"A-1 コンポーネント「{c}」（.github/labels.json）の行が無い。`なし: 理由` か `未整備: メモ` でも書く" for c in components if c not in seen]
    return problems


def widen(paths):
    """`X/src/main`・`X/src` はモジュールの置き場所なので、`X/Module.md`・`X/build.gradle.kts` も同じコンポーネントに数える。"""
    out = list(paths)
    for p in paths:
        m = re.fullmatch(r"([^/]+)/src(?:/main)?", p)
        if m and m.group(1) not in out:
            out.append(m.group(1))
    return out


def owner_of(path, locations):
    """場所がいちばん長く合うコンポーネント。どこにも入らなければ None。"""
    best, size = None, -1
    for name, paths in locations.items():
        for p in paths:
            if matches(path, p) and len(p) > size:
                best, size = name, len(p)
    return best


def is_generated(path):
    return bool(GENERATED_PARTS & set(path.split("/")))


def analyse(rows, bench_rows, bench, changes, added, version):
    """変更（{パス: (足した行, 消した行)}）を行ごとに数える。added は増えた公開宣言のパスの一覧。"""
    locations = {r["コンポーネント"]: widen(bench.paths_of(r)) for r in bench_rows}
    bench_by_name = {r["コンポーネント"]: r for r in bench_rows}
    cells = {r["コンポーネント"]: {m: parse_cell(r[m]) for m in MEANS} for r in rows}

    def paths_of(name, means):
        kind, value = cells[name][means]
        return value if kind == "paths" and means != "探索" else []

    test_patterns = {name: paths_of(name, "テスト") for name in cells}
    show_patterns = {name: paths_of(name, "見本") for name in cells}
    # テストと見本（golden・snapshot・生成物）は、本体の変更には数えない（それぞれの欄で数える）
    is_aux = lambda f: any(matches(f, p) for ps in (*test_patterns.values(), *show_patterns.values()) for p in ps)  # noqa: E731

    out, outside = {}, []
    for row in rows:
        name = row["コンポーネント"]
        own = [f for f in changes if owner_of(f, locations) == name and not is_aux(f) and any(changes[f])]  # 画像など行数の無い変更は数えない
        out[name] = {
            "row": row, "cells": cells[name], "bench": bench_by_name.get(name),
            "body": own, "lines": (sum(changes[f][0] for f in own), sum(changes[f][1] for f in own)),
            "test": [f for f in changes if any(matches(f, p) for p in test_patterns[name])],
            "sample": [f for f in changes if any(matches(f, p) for p in paths_of(name, "サンプル")) and not is_generated(f)],
            "show": [f for f in changes if any(matches(f, p) for p in paths_of(name, "見本"))],
            "decls": sum(1 for p in added if owner_of(p, locations) == name),
        }
    outside = sorted(f for f in changes if owner_of(f, locations) is None and not is_aux(f))
    want = f"v{version}"
    for name, d in out.items():
        d["verdict"], d["need"], d["note"] = judge(d, want)
    return out, outside


def judge(d, want):
    """(判定の 1 行, 要確認の一覧, 注意の一覧)。"""
    reviewed = d["row"]["確認した版"]
    need, note = [], []
    cells = d["cells"]
    if not d["body"]:
        return ("変更なし" + ("" if reviewed == want else "（確認した版を上げてよい）")), need, note
    n = len(d["body"])
    if reviewed == UNREVIEWED:
        need.append("この行はまだ誰も見直していない（未確認）")
    if cells["テスト"][0] == "paths" and not d["test"]:
        need.append(f"本体を {n} ファイル変えたが、テストは 1 つも変わっていない")
    if cells["テスト"][0] == "gap":
        need.append(f"テストが未整備（{cells['テスト'][1]}）")
    if d["decls"]:
        if cells["サンプル"][0] == "paths" and not d["sample"]:
            need.append(f"公開宣言が {d['decls']} 件増えたが、サンプルは変わっていない（15 の 1-a で出るか）")
        if cells["サンプル"][0] == "gap":
            need.append(f"公開宣言が {d['decls']} 件増えたが、サンプルが未整備")
        if cells["見本"][0] == "paths" and not d["show"]:
            note.append(f"公開宣言が {d['decls']} 件増えたが、見本は変わっていない")
    if cells["探索"][0] == "gap":
        note.append("探索のチャーターが無い")
    verdict = "**要確認**" if need else ("注意" if note else "揃っている")
    return verdict, need, note


def means_cell(means, d):
    kind, value = d["cells"][means]
    if kind == "gap":
        return "未整備"
    if kind == "none":
        return "なし"
    if means == "探索":
        return "・".join(value)
    changed = {"テスト": d["test"], "サンプル": d["sample"], "見本": d["show"]}[means]
    return f"{len(changed)} 件変更" if changed else "変更なし"


def bench_cell(bench, bench_mod):
    """ベンチは 12 が見直す。ここは並べるだけ（本数と、対応表の確認した版）。"""
    if not bench:
        return "?"
    version = bench["確認した版"]
    return f"なし・{version}" if bench["ベンチ"] == bench_mod.NONE else f"{len(bench_mod.benches_of(bench))} 本・{version}"


def render(report, outside, problems, base, version, subjects, bench_mod):
    L = []
    p = L.append
    p(f"# 影響コンポーネントごとの検証の網羅の材料（基準 {base or '?'} → HEAD、今回の版 {version}）")
    p("")
    p(f"- 表: `{TABLE}`（テスト・サンプル・見本・探索）と `benchmark/README.md`（ベンチ）。コンポーネントの場所は後者の「場所」列")
    p("- 「変更」は基準からの本体（テスト・サンプルを除く）のファイル数。「公開宣言」は増えた公開宣言（Kotlin の top-level）")
    p("- 判定は目安。**要確認**はテストの変更が無い・サンプルが変わっていない・行が未確認のもの、注意は見本・探索の薄いもの")
    p("- ベンチの列は本数と対応表の確認した版。見直すのは 12（判定には入れない）")
    p("")
    p("## A. 表と実物の食い違い（直す）")
    p("")
    L += [f"- {m}" for m in problems] or ["- なし"]
    p("")
    p("## B-1. コンポーネント × 手段")
    p("")
    if not base:
        p("- 基準のタグが無い（`git fetch --unshallow --tags origin`、または `--base`）")
        p("")
    p("| コンポーネント | 変更 | 公開宣言 | テスト | サンプル | 見本 | ベンチ | 探索 | 判定 |")
    p("|---|---|---|---|---|---|---|---|---|")
    for name, d in report.items():
        change = "変更なし" if not d["body"] else f"{len(d['body'])} ファイル +{d['lines'][0]} −{d['lines'][1]}"
        p(f"| {name} | {change} | {d['decls'] or '·'} | {means_cell('テスト', d)} | {means_cell('サンプル', d)} | "
          f"{means_cell('見本', d)} | {bench_cell(d['bench'], bench_mod)} | {means_cell('探索', d)} | {d['verdict']} |")
    p("")
    p("## B-2. 変わったコンポーネント")
    p("")
    changed = {n: d for n, d in report.items() if d["body"]}
    if not changed:
        p("- なし")
    for name, d in changed.items():
        p(f"### {name}（{d['verdict']}）")
        p("")
        for item in d["need"]:
            p(f"- **要確認**: {item}")
        for item in d["note"]:
            p(f"- 注意: {item}")
        nones = [(m, d["cells"][m][1]) for m in MEANS if d["cells"][m][0] == "none"]
        if nones and d["decls"]:  # 公開宣言が増えたなら、「要らない」理由が今も正しいかを読み直す
            for m, reason in nones:
                p(f"- {m}は「なし」: {reason}（公開宣言が増えたので、理由が今も正しいか）")
        elif nones:
            p(f"- 「なし」の欄: {'・'.join(m for m, _ in nones)}（理由は表）")
        for s in subjects.get(name, [])[:SUBJECTS_PER_COMPONENT]:
            p(f"- 変更: {s}")
        extra = len(subjects.get(name, [])) - SUBJECTS_PER_COMPONENT
        if extra > 0:
            p(f"- …ほかコミット {extra} 件")
        p("")
    p("## B-3. 残っている穴（変わったかに関わらず）")
    p("")
    gaps = [(n, m, d["cells"][m][1]) for n, d in report.items() for m in MEANS if d["cells"][m][0] == "gap"]
    L += [f"- {n} の{m}: {memo}" for n, m, memo in gaps] or ["- なし"]
    p("")
    p("## B-4. どのコンポーネントの場所にも入らない変更")
    p("")
    if outside:
        p(f"{len(outside)} ファイル。コンポーネントに数えられていない（書類・ビルド設定など）。"
          "利用者に届くものや、ある手段が見るべきものなら、`benchmark/README.md` の対応表の「場所」に足す。")
        p("")
        groups = {}
        for f in outside:
            groups.setdefault(str(Path(f).parent) if "/" in f else "（直下のファイル）", []).append(f)
        ordered = sorted(groups.items(), key=lambda kv: (-len(kv[1]), kv[0]))
        for top, files in ordered[:15]:
            names = "、".join(f"`{Path(f).name}`" for f in files[:3])
            p(f"- `{top}` {len(files)} ファイル（{names}{'…' if len(files) > 3 else ''}）")
        if len(ordered) > 15:
            p(f"- …ほか {len(ordered) - 15} か所")
    else:
        p("- なし")
    p("")
    p("## B-5. 手段ごとの詳細")
    p("")
    p("- テスト: 8（`ci-checks.md`）。落ちたら priority 10")
    p("- 絵（IDE の画面）: 10-6（`ide-plugin-screens.md`）。IDE 以外の見本はこの表の「見本」")
    p("- ベンチ: 12（`benchmark.md`）")
    p("- 探索: 13（`exploratory-<コンポーネント>.md`）")
    p("- サンプル: 15（`sample-coverage.md`）。増えた公開宣言のうちサンプルに出ないものの一覧はそちら")
    return "\n".join(L) + "\n"


def current_version(root):
    toml = (Path(root) / "gradle" / "libs.versions.toml").read_text(encoding="utf-8")
    m = re.search(r'^katachi\s*=\s*"([^"]+)"', toml, re.M)
    return m.group(1) if m else "?"


def latest_tag(root):
    tags = [t for t in git(root, "tag", "-l", "v*").split() if re.fullmatch(r"v\d+\.\d+\.\d+", t)]
    return max(tags, key=lambda t: tuple(int(x) for x in t[1:].split("."))) if tags else None


def changes_since(root, base):
    """{パス: (足した行, 消した行)}。バイナリは (0, 0)。改名は新しい名前。"""
    out = {}
    for line in git(root, "diff", "--numstat", "--no-renames", base, "HEAD").splitlines():
        a, d, path = line.split("\t", 2)
        out[path] = (int(a) if a.isdigit() else 0, int(d) if d.isdigit() else 0)
    return out


def added_declarations(root, base):
    """基準から増えた公開宣言（利用者が書くものの候補）の、宣言のあるパスの一覧。"""
    import public_api as api
    base_decls = api.scan_ref(root, base)
    if base_decls is None:
        return []
    current = api.public_only(api.scan_worktree(root))
    status, _ = api.compare(current, api.public_only(base_decls))
    new = [d for d in current if status.get(id(d)) == "追加" and d.kind != "constructor"
           and d.category != "internal-api" and not d.in_internal_package]
    top = [d for d in new if not d.owners or all(o.qualified != ".".join(d.owners) for o in new)]
    return [d.path for d in top]


def subjects_by_component(root, base, bench, bench_rows):
    out = {}
    for row in bench_rows:
        paths = bench.paths_of(row)
        out[row["コンポーネント"]] = git(root, "log", "--no-merges", "--format=%s", f"{base}..HEAD", "--", *paths).splitlines()
    return out


def check(root, base=None, changes=None, added=None, subjects=None):
    root = Path(root)
    bench = load_benchmark(root)
    bench_rows = bench.read_table(root)
    components = bench.components(root)
    text = (root / TABLE).read_text(encoding="utf-8") if (root / TABLE).exists() else ""
    rows, problems = read_table(text)
    charters = {p.stem for p in (root / CHARTERS).glob("*.md")}
    problems += table_problems(root, rows, components, charters)
    version = current_version(root)
    if changes is None:
        changes = changes_since(root, base) if base else {}
    if added is None:
        added = added_declarations(root, base) if base else []
    if subjects is None:
        subjects = subjects_by_component(root, base, bench, bench_rows) if base else {}
    report, outside = analyse(rows, bench_rows, bench, changes, added, version)
    text = render(report, outside, problems, base, version, subjects, bench)
    return {"text": text, "problems": problems, "report": report, "rows": len(rows)}


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--base", help="基準（既定は最新の vX.Y.Z タグ）")
    ap.add_argument("--release-dir", help="<dir>/tmp/component-coverage-material.md に書く（無ければ標準出力）")
    a = ap.parse_args()
    root = Path(git(Path.cwd(), "rev-parse", "--show-toplevel").strip() or ".")
    out = check(root, a.base or latest_tag(root))
    if a.release_dir:
        path = Path(a.release_dir) / "tmp" / "component-coverage-material.md"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(out["text"], encoding="utf-8")
        print(f"書きました: {path}")
        report = out["report"]
        changed = [d for d in report.values() if d["body"]]
        need = [d for d in changed if d["need"]]
        gaps = sum(1 for d in report.values() for m in MEANS if d["cells"][m][0] == "gap")
        print(f"A（直す）{len(out['problems'])} 件 / 行 {out['rows']} 件 / 変わった行 {len(changed)} 件 / 要確認 {len(need)} 件 / 未整備 {gaps} 件")
    else:
        print(out["text"])
    sys.exit(1 if out["problems"] else 0)


if __name__ == "__main__":
    main()

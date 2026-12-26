#!/usr/bin/env python3
"""リリース前チェックの 15（サンプルの点検）の材料を出す。

`sample/` の 4 つ（jvm・android・kmp・custom-processor）は、利用者が写す見本であり、結合テストでもある。
CI（`checkSample*`）が見るのは「今の定義で緑になる」ことだけで、次の 2 つは誰も見ない。

  A. 新しい版で使えるようになった機能を、サンプルが見せているか（増えた機能がサンプルのどこにも出ない）
  B. 見本として機能しているか（非推奨の書き方・古いコメント・切れたリンク・サンプル同士の食い違い）

このスクリプトは材料を並べるだけで、判断はしない（オーケストレータと subagent が読んで決める）。

  1. 新しい機能が盛り込まれているか
       1-a 基準（直前のタグ）から増えた公開宣言（public・experimental）× サンプル 4 つ（出る回数）
       1-b 基準から増えた CLI のサブコマンド・オプション、Gradle プラグインの公開メンバ × サンプル
       1-c 公開 DSL の全体 × サンプル（増えたかに関わらず、どのサンプルにも出ない宣言）
  2. 見本として機能しているか
       2-a サンプルが使っている `@Deprecated` の宣言・基準から消えた名前
       2-b サンプルのコメント・README の「状態の主張」（まだ・予定・今後…）
       2-c サンプルの README の相対リンクが切れていないか・README が挙げる件数と実物
       2-d サンプルの配線（`sample/` の各ディレクトリに `checkSample*` が在るか・CI が回しているか）

**すべて目安。**宣言は字句走査で拾う（check-docs-against-impl/scripts/public_api.py の説明を参照）。出てきた行が本当に
その API の話か、サンプルが見せるべきものかは読んで決める。公開 API の大半は、利用者が定義に書かない部品
（processor の内部・型の部品）なので、1-a の「出ない」は候補にすぎない。

Gradle を使わず数秒で終わるので、ほかの手順と重ねてよい。サンプルが動くか（`checkSample*`）は 8（CI と同等のチェック）が見る。

使い方（リポジトリの直下で）:
  python3 .claude/skills/prerelease/scripts/check-sample-coverage.py --release-dir .local/release-v<版>   # <dir>/tmp/sample-coverage-material.md に書く
  python3 .claude/skills/prerelease/scripts/check-sample-coverage.py                                      # 標準出力に出すだけ
  python3 .claude/skills/prerelease/scripts/check-sample-coverage.py --base v0.4.0                        # 基準を指定する
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "check-docs-against-impl" / "scripts"))
import public_api as api  # noqa: E402

SAMPLE_ROOT = "sample"
# サンプルの「書いたもの」。生成物（docs/・snapshots/・build/）は数えない（生成は定義から出るので、数えると何でも出てしまう）
SAMPLE_SUFFIXES = {".kt", ".kts", ".md", ".toml", ".properties", ".json"}
SKIP_PARTS = {"build", ".gradle", ".kotlin", "docs", "snapshots", "node_modules"}
COMMAND_SPECS = "katachi-script/src/main/kotlin/me/tbsten/katachi/script/internal/COMMAND_SPECS.kt"
MD_LINK = re.compile(r"\]\(([^)#\s]+)(?:#[^)]*)?\)")
STATE_CLAIM = re.compile(
    r"まだ|予定|今後|将来|現時点|現状|現在は|いずれ|未対応|未実装|対応していません|サポートしていません|"
    r"\bnot yet\b|\bnot supported\b|\bwill be\b|\bin the future\b|\bTODO\b|\bFIXME\b"
)


def git(root, *args):
    return subprocess.run(["git", "-C", str(root), *args], capture_output=True, text=True).stdout


def samples(root):
    return sorted(p.name for p in (root / SAMPLE_ROOT).iterdir() if p.is_dir() and (p / "settings.gradle.kts").exists())


class SampleIndex:
    """サンプルごとの全行（書いたものだけ）。名前が単語として出てくる行を引く。"""

    def __init__(self, root):
        self.root = root
        self.names = samples(root)
        self.lines = {n: {} for n in self.names}
        for n in self.names:
            for f in sorted((root / SAMPLE_ROOT / n).rglob("*")):
                rel = f.relative_to(root / SAMPLE_ROOT / n)
                if f.is_file() and f.suffix in SAMPLE_SUFFIXES and not (SKIP_PARTS & set(rel.parts)) \
                        and f.name != "katachi-baseline.json":
                    self.lines[n][f.relative_to(root).as_posix()] = f.read_text(encoding="utf-8").split("\n")

    def hits(self, name, member=False):
        """{サンプル名: [(path, 行, 本文)]}。member なら `.name` / `name(` / `name =` / `name {` の形だけ。"""
        n = re.escape(name)
        word = re.compile(rf"(?:\.{n}(?!\w)|(?<![\w.])(?<!val )(?<!var ){n}\s*(?:\(|=(?!=)|\s*\{{))" if member else rf"(?<!\w){n}(?!\w)")
        return {s: [(p, no, l.strip()) for p, ls in files.items() for no, l in enumerate(ls, 1) if word.search(l)]
                for s, files in self.lines.items()}

    def counts(self, name, member=False):
        return {s: len(h) for s, h in self.hits(name, member).items()}


def count_cells(index, counts):
    return " | ".join(str(counts[s]) if counts[s] else "·" for s in index.names)


def cli_surface(text):
    commands = set(re.findall(r"CommandSpec\(\s*\"([a-z][\w-]*)\"", text))
    options = set(re.findall(r"\"(--[a-z][\w-]*)\"", text))
    return commands, options


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", help="基準（既定は最新の vX.Y.Z タグ）")
    ap.add_argument("--release-dir", help="<dir>/tmp/sample-coverage-material.md に書く（無ければ標準出力）")
    a = ap.parse_args()

    root = api.repo_root()
    base = a.base or api.latest_release_tag(root)
    if not base:
        sys.exit("vX.Y.Z のタグが無いので基準が決まりません（`git fetch --unshallow --tags origin`）。--base で渡してください")
    base_decls = api.scan_ref(root, base)
    if base_decls is None:
        sys.exit(f"基準 {base} が git に見つかりません")

    current_all = api.scan_worktree(root)
    current = api.public_only(current_all)
    status, removed = api.compare(current, api.public_only(base_decls))
    idx = SampleIndex(root)
    header = "| 宣言 | " + " | ".join(idx.names) + " |"
    rule = "|---|" + "---|" * len(idx.names)
    out = []
    p = out.append

    toml = (root / "gradle/libs.versions.toml").read_text(encoding="utf-8")
    version = (re.search(r'^katachi\s*=\s*"([^"]+)"', toml, re.M) or [None, "?"])[1]
    nfiles = {s: len(f) for s, f in idx.lines.items()}
    p(f"# サンプルの点検の材料（基準 {base} → HEAD、今回の版 {version}）")
    p("")
    p("- サンプル: " + "・".join(f"`{s}`（{nfiles[s]} ファイル）" for s in idx.names)
      + "。数えるのは書いたもの（`.kt`・`.kts`・`.md`・`.toml`…）だけで、生成物（`docs/`・`snapshots/`）は数えない")
    p("- 表の数字は、その名前が単語として出てくる行の数（`·` は 0）。名前が一般的なものは別物も拾うので、読んで決める")
    p("")

    # ---- 1. 新しいもの ----
    p("## 1. 新しい機能が盛り込まれているか")
    p("")
    p("### 1-a. 基準から増えた公開宣言（public・experimental）× サンプル")
    p("")
    added = [d for d in current if status.get(id(d)) == "追加" and d.kind != "constructor" and d.category != "internal-api"
             and not d.in_internal_package]
    top_added = [d for d in added if not d.owners or all(o.qualified != ".".join(d.owners) for o in added)]
    rows, seen = [], set()
    for d in top_added:
        if (d.qualified, d.kind) in seen:
            continue  # オーバーロードは 1 つにまとめる
        seen.add((d.qualified, d.kind))
        rows.append((d, idx.counts(d.name, member=bool(d.owners))))
    parts = lambda d: d.kind in ("class", "interface") and re.search(r"(Exception|Scope|Allow|Required|Config|Shadows)$", d.name)
    absent = [(d, c) for d, c in rows if not any(c.values())]
    absent_parts = [d for d, _ in absent if parts(d)]
    rows = [(d, c) for d, c in rows if not (parts(d) and not any(c.values()))]
    absent = [(d, c) for d, c in absent if not parts(d)]
    p(f"{len(rows) + len(absent_parts)} 件（型ごと増えたものは型だけ）。**どのサンプルにも出ない: {len(absent) + len(absent_parts)} 件**"
      f"（うち例外・Scope・Allow・Required・Config など型の部品 {len(absent_parts)} 件は表から外した）。"
      "利用者が定義に書く機能なのにここに在るものが、サンプルに足す候補。processor の内部・型の部品は出なくてよい。")
    p("")
    if rows:
        p(header)
        p(rule)
        for d, c in sorted(rows, key=lambda r: (any(r[1].values()), r[0].qualified)):
            p(f"| [{d.category}] {d.kind} `{d.qualified}` | {count_cells(idx, c)} |")
    else:
        p("（増えた公開宣言は無い）")
    p("")
    p("出所:")
    for d, _ in absent[:60]:
        p(f"- `{d.qualified}` — {api.file_uri(root, d.path, d.line)}")
    if len(absent) > 60:
        p(f"- …ほか {len(absent) - 60} 件")
    p("")

    p("### 1-b. 基準から増えた CLI のサブコマンド・オプション、Gradle プラグインの公開メンバ")
    p("")
    now_cmds, now_opts = cli_surface((root / COMMAND_SPECS).read_text(encoding="utf-8"))
    base_text = git(root, "show", f"{base}:{COMMAND_SPECS}")
    base_cmds, base_opts = cli_surface(base_text) if base_text else (set(), set())
    new_cli = [("サブコマンド", sorted(now_cmds - base_cmds)), ("オプション", sorted(now_opts - base_opts))]
    if any(names for _, names in new_cli):
        p(header.replace("宣言", "CLI"))
        p(rule)
        for kind, names in new_cli:
            for n in names:
                p(f"| {kind} `{n}` | {count_cells(idx, idx.counts(n))} |")
    else:
        p("- 増えた CLI のサブコマンド・オプション: なし")
    p("")
    now_java, base_java = api.java_api_worktree(root), api.java_api_ref(root, base)
    new_java = sorted(k for k in now_java if k not in base_java)
    p(f"- 増えた Gradle プラグインの公開メンバ: {len(new_java)} 件" + ("" if new_java else "（なし）"))
    if new_java:
        p("")
        p(header.replace("宣言", "Gradle プラグイン"))
        p(rule)
        for owner, name in new_java:
            p(f"| `{owner}.{name}` | {count_cells(idx, idx.counts(name, member=True))} |")
    p("")
    p("サンプルは CLI を直接は呼ばない（Gradle のタスクと README の手順で見せる）。サブコマンド・オプションが `0` なのは自然なことが多い。"
      "見るのは「README の手順や build 設定に出すべき新機能か」。")
    p("")

    p("### 1-c. 公開 DSL の全体 × サンプル（増えたかに関わらず、どのサンプルにも出ないもの）")
    p("")
    tops = [d for d in current if not d.owners and d.category == "public" and not d.in_internal_package
            and d.kind in ("fun", "class", "object", "interface", "typealias", "val") and d.module == ":katachi"]
    cells, seen = [], set()
    for d in tops:
        if (d.qualified, d.kind) in seen:
            continue
        seen.add((d.qualified, d.kind))
        cells.append((d, idx.counts(d.name)))
    missing = [d for d, c in cells if not any(c.values())]
    p(f":katachi の最上位の公開宣言 {len(cells)} 件のうち、どのサンプルにも出ないもの: {len(missing)} 件。"
      "**1 つのサンプルだけが見せている宣言**（他のサンプルでも見せるべきか）は、下の表で数字が 1 列だけのもの。")
    p("")
    one_sided = [(d, c) for d, c in cells if sum(1 for v in c.values() if v) == 1]
    p(f"- 1 つのサンプルだけに出る: {len(one_sided)} 件")
    for d, c in one_sided[:40]:
        only = next(s for s, v in c.items() if v)
        p(f"  - `{d.name}`（{d.kind}）— `{only}` だけ")
    if len(one_sided) > 40:
        p(f"  - …ほか {len(one_sided) - 40} 件")
    p(f"- どのサンプルにも出ない: {len(missing)} 件" + ("" if missing else "（なし）"))
    for d in missing[:80]:
        status_mark = "（今回増えた）" if status.get(id(d)) == "追加" else ""
        p(f"  - {d.kind} `{d.qualified}`{status_mark} — {api.file_uri(root, d.path, d.line)}")
    if len(missing) > 80:
        p(f"  - …ほか {len(missing) - 80} 件")
    p("")

    # ---- 2. 見本として機能しているか ----
    p("## 2. 見本として機能しているか")
    p("")
    p("### 2-a. サンプルが使っている非推奨の宣言・基準から消えた名前")
    p("")
    by_name, member_only = {}, {}
    for d in current_all:
        if d.public and d.kind != "constructor":
            by_name.setdefault(d.name, []).append("Deprecated" in d.annotations)
            member_only[d.name] = member_only.get(d.name, True) and bool(d.owners)
    deprecated = sorted(n for n, flags in by_name.items() if all(flags))
    mixed = sorted(n for n, flags in by_name.items() if any(flags) and not all(flags))
    p(f"今の公開 API で、同じ名前の宣言がすべて `@Deprecated` の名前: {len(deprecated)} 件。")
    p(f"（一部のオーバーロードだけ `@Deprecated` の名前 {len(mixed)} 件は、名前では見分けられないので数えない: "
      f"{', '.join('`' + n + '`' for n in mixed[:20])}。サンプルが古いほうの形を呼んでいないかは、コンパイルの警告で見る）")
    p("")
    used = []
    for name in deprecated:
        for s, hs in idx.hits(name, member=member_only[name]).items():
            for h in hs:
                used.append((name, s, h))
    p(f"- サンプルに出る非推奨の名前: {len(used)} 行" + ("" if used else "（なし）"))
    for name, s, (path, no, text) in used[:30]:
        p(f"  - `{name}` — {api.file_uri(root, path, no)}  {text[:120]}")
    suppress = []
    for s, files in idx.lines.items():
        for path, ls in files.items():
            if path.endswith((".kt", ".kts")):
                suppress += [(path, no, l.strip()) for no, l in enumerate(ls, 1) if re.search(r"@Suppress\(\"DEPRECATION|@file:Suppress\(\"DEPRECATION", l)]
    p(f"- `DEPRECATION` の警告を抑えている行: {len(suppress)} 件" + ("" if suppress else "（なし）"))
    for path, no, text in suppress:
        p(f"  - {api.file_uri(root, path, no)}  {text[:120]}")
    current_names = {d.name for d in current_all}
    gone = sorted({d.name for d in removed if d.kind != "constructor" and d.name != "Companion"} - current_names)
    gone_used = [(n, s, h) for n in gone for s, hs in idx.hits(n).items() for h in hs]
    p(f"- 基準から消えた・改名した名前が、サンプルのコメント・README に出る: {len(gone_used)} 行" + ("" if gone_used else "（なし）"))
    for name, s, (path, no, text) in gone_used[:30]:
        p(f"  - `{name}` — {api.file_uri(root, path, no)}  {text[:120]}")
    p("")

    p("### 2-b. サンプルのコメント・README の「状態の主張」")
    p("")
    claims = []
    for s, files in idx.lines.items():
        for path, ls in files.items():
            if path.endswith(".toml") or path.endswith(".properties"):
                continue
            claims += [(path, no, l.strip()) for no, l in enumerate(ls, 1) if STATE_CLAIM.search(l)]
    p(f"{len(claims)} 行。書いたときは正しくても、実装が進んで嘘になったものが混ざる。今の実装と合っているかを読む。")
    p("")
    for path, no, text in claims[:80]:
        p(f"- {api.file_uri(root, path, no)}  {text[:140]}")
    if len(claims) > 80:
        p(f"- …ほか {len(claims) - 80} 行")
    p("")

    p("### 2-c. サンプルの README の相対リンク・件数")
    p("")
    broken = []
    for readme in sorted((root / SAMPLE_ROOT).rglob("README.md")):
        if SKIP_PARTS & set(readme.relative_to(root / SAMPLE_ROOT).parts):
            continue
        for no, line in enumerate(readme.read_text(encoding="utf-8").split("\n"), 1):
            for target in MD_LINK.findall(line):
                if re.match(r"[a-z]+:", target):
                    continue
                if not (readme.parent / target).resolve().exists():
                    broken.append((readme.relative_to(root).as_posix(), no, target))
    p(f"- 切れた相対リンク: {len(broken)} 件" + ("" if broken else "（なし）"))
    for path, no, target in broken:
        p(f"  - {api.file_uri(root, path, no)}  → `{target}`")
    build = (root / "build.gradle.kts").read_text(encoding="utf-8")
    held = re.findall(r"SampleBaseline\([^)]*?heldBack\s*=\s*(\d+)", build, re.S)
    p(f"- ルートの `build.gradle.kts` が確かめる棚上げの件数（`heldBack`）: {', '.join(held) or '（見つからない）'}。"
      "`sample/README.md` の「残してある違反」の表の件数と合っているか読む")
    p("")

    p("### 2-d. サンプルの配線")
    p("")
    ci = (root / ".github/workflows/ci.yml").read_text(encoding="utf-8")
    for n in idx.names:
        suffix = "".join(w.capitalize() for w in re.split(r"[-_]", n))
        in_build = f'"{n}",' in build
        in_ci = f"checkSample{suffix}" in ci
        p(f"- `{n}`: `checkSample{suffix}` が root の build に{'登録されている' if in_build else '**登録されていない**'} / ci.yml に{'ある' if in_ci else '**無い**'}")
    p("")

    text = "\n".join(out) + "\n"
    if a.release_dir:
        dest = Path(a.release_dir) / "tmp" / "sample-coverage-material.md"
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text(text, encoding="utf-8")
        print(f"書きました: {dest}")
    else:
        print(text)


if __name__ == "__main__":
    main()

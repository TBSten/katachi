#!/usr/bin/env python3
"""リリース前チェックの 14（katachi skill の版チェック）の材料を出す。

利用者は `gh skill install TBSten/katachi katachi` で skill を入れる。これは**最新のタグ付き Release の `skills/katachi/`**
を入れるので、skill は「タグを打った時点の中身」が利用者に届き、タグのあとに直しても次のリリースまで届かない。
リリースする版の実装・ドキュメントと合っているかを、タグの前に 1 回確かめる。

check-docs-against-impl（5）の API 差分の走査は docs しか見ない（`public_api.DOC_GLOBS`）ので、削除・改名した API が
skill に残っても拾えない。`KatachiSkillSpec`（CI）は skill の `katachi <コマンド>` が CLI にあること・相対リンク・
チェックリストの項目 id だけを見る。この 2 つの隙間を、材料として並べる（判断はオーケストレータと subagent）。

  1. 古いものが残っていないか
       1-a skill の `import me.tbsten.katachi.…` が、今の公開 API に在るか
       1-b 基準（直前のタグ）から消えた・動いた・区分が変わった公開宣言が、skill に出てくる行
       1-c skill が名指しする違反の種類 `[UnexpectedFile]` が、実装の `label` に在るか
       1-d 「experimental」と書いた行の名前が、今も `@ExperimentalKatachiApi` か
       1-e 版・要件の直書き（`0.4.0`・`Kotlin 2.2`・`JDK 17`）
  2. 新しいものが入っているか
       2-a 基準から増えた公開宣言（public・experimental）と、skill・docs に出る回数
       2-b 基準から増えた CLI のサブコマンド・オプションと、skill に出る回数
       2-c 実装にある違反の種類で、skill の違反の表に無いもの
  3. タグまでに入れるもの（タイミング）
       3-a 基準からの skill のコミット（このリリースに入る skill の変更）
       3-b skill が張る docs の URL が、docs に在るか・最新の凍結版に在るか（無ければ今回の docs の deploy まで 404）
       3-c skill が開発版（/katachi/dev/）を指していないか

**すべて目安。**宣言は字句走査で拾う（check-docs-against-impl/scripts/public_api.py の説明を参照）。出てきた行が本当に
その API の話か、skill に足すべきかは読んで決める。skill は「API は docs を読む」立てなので、増えた API の大半は skill に
要らない（2-a の「docs に在って skill に無い」は、skill の手順そのものが頼っているものだけを拾う）。

Gradle を使わず数秒で終わるので、ほかの手順と重ねてよい。

使い方（リポジトリの直下で）:
  python3 .claude/skills/prerelease/scripts/check-skill-version.py --release-dir .local/release-v<版>   # <dir>/tmp/skill-version-material.md に書く
  python3 .claude/skills/prerelease/scripts/check-skill-version.py                                      # 標準出力に出すだけ
  python3 .claude/skills/prerelease/scripts/check-skill-version.py --base v0.4.0                         # 基準を指定する
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "check-docs-against-impl" / "scripts"))
import public_api as api  # noqa: E402

SKILL_DIR = "skills/katachi"
TEXT_SUFFIXES = {".md", ".html", ".json", ".kt", ".kts", ".sh", ".txt", ".yml", ".yaml"}
# 実装の側（違反の label・CLI の定義）を読む場所
IMPL_SRC = ("katachi/src/main", "katachi-konsist/src/main", "katachi-konture/src/main")
COMMAND_SPECS = "katachi-script/src/main/kotlin/me/tbsten/katachi/script/internal/COMMAND_SPECS.kt"
DOCS_ROOT = "docs/src/content/docs"
SITE = "https://tbsten.github.io/katachi/"
# 公開サイトの URL のうち、docs/src/content/docs の本文でないもの（生成物・public/）
GENERATED_PATHS = ("api-docs", "llms.txt", "llms-full.txt", "sitemap", "install/", "slides/", "ja/")

IMPORT = re.compile(r"^\s*import\s+(me\.tbsten\.katachi[\w.]*?)(\.\*)?\s*(?:as\s+\w+)?\s*$")
VIOLATION_TAG = re.compile(r"\[([A-Z][a-z]+(?:[A-Z][a-z]+)+)\]")  # [UnexpectedFile]（[OK]・[WARN] は拾わない）
LABEL_DEF = re.compile(r"val label: String get\(\)\s*=\s*\"([A-Z]\w+)\"")
VERSION_LITERAL = re.compile(r"(?<![\w.])v?\d+\.\d+\.\d+(?:-[\w.]+)?(?![\w.])")
REQUIREMENT = re.compile(r"(?:Kotlin|JDK|JVM|Gradle|Java)\s+\d+(?:\.\d+)*(?:\s+or\s+(?:later|newer))?")
URL = re.compile(re.escape(SITE) + r"[\w./#-]*")


def git(root, *args):
    return subprocess.run(["git", "-C", str(root), *args], capture_output=True, text=True).stdout


def skill_files(root):
    return [p for p in sorted((root / SKILL_DIR).rglob("*")) if p.is_file() and p.suffix in TEXT_SUFFIXES]


class SkillIndex:
    """skill の全行。名前が単語として出てくる行を引く。"""

    def __init__(self, root):
        self.root = root
        self.lines = {p.relative_to(root).as_posix(): p.read_text(encoding="utf-8").split("\n") for p in skill_files(root)}

    def hits(self, name, member=False, include_html=False):
        n = re.escape(name)
        word = re.compile(rf"(?:\.{n}(?!\w)|(?<![\w.]){n}\s*(?:\(|=(?!=)|\s*\{{))" if member else rf"(?<!\w){n}(?!\w)")
        return [(p, no, l.strip()) for p, ls in self.lines.items() if include_html or not p.endswith(".html")
                for no, l in enumerate(ls, 1) if word.search(l)]


def fmt_hits(root, hits, limit=4, indent="  "):
    out = [f"{indent}- {api.file_uri(root, p, no)}  {text[:120]}" for p, no, text in hits[:limit]]
    if len(hits) > limit:
        out.append(f"{indent}- …ほか {len(hits) - limit} か所")
    return out


def impl_labels(root, ref=None):
    """実装の違反の種類（`override val label: String get() = "UnexpectedFile"`）。"""
    found = set()
    for src in IMPL_SRC:
        if ref:
            names = [p for p in git(root, "ls-tree", "-r", "--name-only", ref, "--", src).split() if p.endswith(".kt")]
            for p in names:
                found |= set(LABEL_DEF.findall(git(root, "show", f"{ref}:{p}")))
        else:
            for f in (root / src).rglob("*.kt"):
                found |= set(LABEL_DEF.findall(f.read_text(encoding="utf-8")))
    return found


def cli_surface(text):
    """COMMAND_SPECS.kt から (サブコマンド, オプション) を拾う。"""
    commands = set(re.findall(r"CommandSpec\(\s*\"([a-z][\w-]*)\"", text))
    options = set(re.findall(r"\"(--[a-z][\w-]*)\"", text))
    return commands, options


def frozen_slug(root):
    text = (root / "docs/src/lib/versions.mjs").read_text(encoding="utf-8")
    m = re.search(r"archivedVersions\s*=\s*\[\s*\{\s*slug:\s*'([^']+)'", text)
    return m.group(1) if m else None


def docs_page_exists(root, base_dir, path):
    """URL のパス（`guides/layout/` や `guides/layout.md`）に当たる docs の本文があるか。"""
    p = re.sub(r"\.md$", "", path.split("#")[0].rstrip("/"))
    stem = Path(root / base_dir / p) if p else Path(root / base_dir / "index")
    return any(Path(f"{stem}{ext}").exists() for ext in (".mdx", ".md")) or any(
        (stem / f"index{ext}").exists() for ext in (".mdx", ".md"))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", help="基準（既定は最新の vX.Y.Z タグ）")
    ap.add_argument("--release-dir", help="<dir>/tmp/skill-version-material.md に書く（無ければ標準出力）")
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
    skill = SkillIndex(root)
    docs = api_docs_index(root)
    out = []
    p = out.append

    toml = (root / "gradle/libs.versions.toml").read_text(encoding="utf-8")
    version = (re.search(r'^katachi\s*=\s*"([^"]+)"', toml, re.M) or [None, "?"])[1]
    p(f"# katachi skill の版チェックの材料（基準 {base} → HEAD、今回の版 {version}）")
    p("")
    p(f"- skill: `{SKILL_DIR}/` {len(skill.lines)} ファイル。利用者には**タグを打った時点の中身**が届く（`gh skill install` は最新のタグ付き Release）")
    p(f"- 公開 API の差分（基準 → HEAD）: 追加 {sum(1 for d in current if status.get(id(d)) == '追加')} / "
      f"削除・改名 {len(removed)} / 変更・移動・区分変更 {sum(1 for d in current if status.get(id(d)) not in (None, '追加'))}")
    p("")

    # ---- 1. 古いもの ----
    p("## 1. 古いものが残っていないか")
    p("")
    all_names = {(d.package, d.name) for d in current_all if d.public}
    packages = {d.package for d in current_all}
    internal_only = {(d.package, d.name) for d in current_all if d.public and d.category == "internal-api"} - {
        (d.package, d.name) for d in current_all if d.public and d.category != "internal-api"}
    p("### 1-a. skill の import が、今の公開 API に在るか")
    p("")
    unresolved, internal_used, imports = [], [], 0
    for path, lines in skill.lines.items():
        for no, line in enumerate(lines, 1):
            m = IMPORT.match(line.replace("&nbsp;", " "))
            if not m:
                continue
            imports += 1
            fq, star = m.group(1), m.group(2)
            pkg, _, name = fq.rpartition(".")
            if star:
                ok = fq in packages
            else:
                ok = (pkg, name) in all_names or fq in packages
            if not ok:
                unresolved.append((path, no, line.strip()))
            elif not star and (pkg, name) in internal_only:
                internal_used.append((path, no, line.strip()))
    p(f"import {imports} 行を確かめた。")
    p("")
    p(f"- 今の公開 API に無い import: {len(unresolved)} 件" + ("" if unresolved else "（なし）"))
    for path, no, text in unresolved:
        p(f"  - {api.file_uri(root, path, no)}  `{text}` ← 消えたか、パッケージが動いた。古い")
    p(f"- `@InternalKatachiApi` だけが持つ名前の import: {len(internal_used)} 件" + ("" if internal_used else "（なし）"))
    for path, no, text in internal_used:
        p(f"  - {api.file_uri(root, path, no)}  `{text}` ← 利用者に勧めてよいものか")
    p("")

    p("### 1-b. 基準から消えた・動いた公開宣言が、skill に出てくる行")
    p("")
    removed_keys = {(d.module, d.qualified) for d in removed}
    top_removed = [d for d in removed if not d.owners or (d.module, ".".join(d.owners)) not in removed_keys]
    current_names = {d.name for d in current}
    shown = 0
    same_name = {}
    for d in top_removed:
        if d.kind == "constructor" or d.name == "Companion":
            continue
        hits = skill.hits(d.name, member=bool(d.owners))
        if not hits:
            continue
        if d.name in current_names:
            # 同名が今もある（メンバが拡張プロパティになった、など）: 名前ごとに 1 行にまとめる
            same_name.setdefault(d.name, [d, 0])[1] = len(hits)
            continue
        shown += 1
        p(f"- 削除・改名 {d.kind} `{d.qualified}` — `{d.package}`（{base}:{d.path}:{d.line}）")
        out.extend(fmt_hits(root, hits))
    if same_name:
        p("- 基準にあった宣言と同名のものが今もあり、skill に出る（メンバが拡張に変わった・別の型へ動いた、など。"
          "書き方が変わっていないか、1-a の import と合わせて読む）:")
        for name, (d, n) in sorted(same_name.items()):
            shown += 1
            p(f"  - `{name}`（基準では `{d.owners and '.'.join(d.owners) + '.' or ''}{name}`、`{d.package}`）— skill に出る {n} か所")
    moved = [d for d in current if status.get(id(d)) not in (None, "追加") and d.kind != "constructor"]
    for d in moved:
        hits = skill.hits(d.name, member=bool(d.owners))
        if not hits:
            continue
        shown += 1
        p(f"- [{status[id(d)]}] {d.kind} `{d.qualified}` — {api.file_uri(root, d.path, d.line)}")
        p(f"  - 今: `{d.signature[:160]}`")
        out.extend(fmt_hits(root, hits))
    if not shown:
        p("（skill に出てくるものは無い）")
    p("")

    p("### 1-c. skill が名指しする違反の種類が、実装に在るか")
    p("")
    labels = impl_labels(root)
    named = {}
    for path, lines in skill.lines.items():
        if path.endswith(".html"):
            continue
        for no, line in enumerate(lines, 1):
            for tag in VIOLATION_TAG.findall(line):
                named.setdefault(tag, []).append((path, no, line.strip()))
    stale = sorted(t for t in named if t not in labels)
    p(f"実装の `label`: {len(labels)} 種（{', '.join(sorted(labels))}）。skill が名指し: {len(named)} 種。")
    p("")
    p(f"- skill にあって実装に無い: {len(stale)} 件" + ("" if stale else "（なし）"))
    for t in stale:
        p(f"  - `[{t}]`")
        out.extend(fmt_hits(root, named[t], 2, "    "))
    p("")

    p("### 1-d. 「experimental」と書いた行の名前が、今も `@ExperimentalKatachiApi` か")
    p("")
    experimental_names = {d.name for d in current_all if d.public and d.category == "experimental"}
    stable_names = {d.name for d in current_all if d.public and d.category == "public"}
    removed_names = {d.name for d in removed} - {d.name for d in current_all}
    flagged = []
    for path, lines in skill.lines.items():
        if path.endswith(".html"):
            continue
        for no, line in enumerate(lines, 1):
            for sentence in re.split(r"(?<=[.;:])\s+", line):
                if not re.search(r"experimental", sentence, re.I):
                    continue
                for tok in re.findall(r"`([^`]+)`", sentence):
                    ident = re.match(r"\.?([A-Za-z_]\w*)", tok.strip())
                    if not ident or ident.group(1) in ("ExperimentalKatachiApi", "OptIn", "file"):
                        continue
                    n = ident.group(1)
                    if n in experimental_names or (n not in stable_names and n not in removed_names):
                        continue  # experimental のまま、または katachi の名前でない（普通の語・コード片）
                    kind = "今は experimental ではない（昇格した？）" if n in stable_names else "基準から消えた名前（改名した？）"
                    flagged.append((path, no, n, kind, line.strip()))
    p(f"今の experimental な公開宣言: {len(experimental_names)} 名。")
    p("")
    p(f"- 「experimental」の行で名指しされているのに experimental でない名前: {len(flagged)} 件" + ("" if flagged else "（なし）"))
    for path, no, n, kind, text in flagged:
        p(f"  - {api.file_uri(root, path, no)}  `{n}` — {kind}")
    p("")

    p("### 1-e. 版・要件の直書き")
    p("")
    literal_lines, requirement_lines = [], []
    for path, lines in skill.lines.items():
        if path.endswith(".html"):
            continue
        for no, line in enumerate(lines, 1):
            if VERSION_LITERAL.search(line):
                literal_lines.append((path, no, line.strip()))
            if REQUIREMENT.search(line):
                requirement_lines.append((path, no, line.strip()))
    p(f"今回の版は `{version}`。skill の中の版の直書き: {len(literal_lines)} 行（`<version>` の置き場は数えない）。")
    p("")
    for path, no, text in literal_lines:
        mark = "" if version in text else "  ← 今回の版でない"
        p(f"- {api.file_uri(root, path, no)}  {text[:140]}{mark}")
    if not literal_lines:
        p("（なし）")
    p("")
    p(f"要件（Kotlin・JDK・Gradle の版）の直書き: {len(requirement_lines)} 行。実装側の根拠と合っているか読む。")
    p("")
    for path, no, text in requirement_lines:
        p(f"- {api.file_uri(root, path, no)}  {text[:140]}")
    impl_reqs = []
    for f in (root / "katachi-script/src/main").rglob("*.kt"):
        for no, line in enumerate(f.read_text(encoding="utf-8").split("\n"), 1):
            if re.search(r"const val \w*(?:MIN|REQUIRED)\w*\s*:", line):
                impl_reqs.append(f"{api.file_uri(root, f.relative_to(root).as_posix(), no)}  {line.strip()[:120]}")
    p("")
    p("実装側の根拠（`doctor`・`scaffold` が使う下限の定数。`KATACHI_MIN_*` は skill の手順が前提にする katachi の最低版）:")
    p("")
    for r in impl_reqs[:12] or ["（見つからない）"]:
        p(f"- {r}")
    p("")

    # ---- 2. 新しいもの ----
    p("## 2. 新しいものが入っているか")
    p("")
    p("### 2-a. 基準から増えた公開宣言（public・experimental）")
    p("")
    added = [d for d in current if status.get(id(d)) == "追加" and d.kind != "constructor" and d.category != "internal-api"
             and not d.in_internal_package]
    top_added = [d for d in added if not d.owners or all(o.qualified != ".".join(d.owners) for o in added)]
    p(f"{len(top_added)} 件（型ごと増えたものは型だけ）。skill は「API は docs を読む」立てなので、**skill の手順そのものが頼るもの**"
      "（導入・更新・違反の直し方で打たせる / 書かせるもの）だけが対象。")
    p("")
    needed, rest, seen = [], [], set()
    for d in top_added:
        if (d.qualified, d.kind) in seen:
            continue  # オーバーロードは 1 つにまとめる
        seen.add((d.qualified, d.kind))
        in_skill = skill.hits(d.name, member=bool(d.owners))
        in_docs = docs(d.name, bool(d.owners))
        (needed if in_docs and not in_skill else rest).append((d, len(in_skill), len(in_docs)))
    p(f"- docs にあって skill に無い: {len(needed)} 件（読んで、skill が頼る話かを決める。`count` のような一般的な名前は docs の別の語も数える）")
    for d, s_, n in needed[:60]:
        p(f"  - [{d.category}] {d.kind} `{d.qualified}` — docs {n} か所 / {api.file_uri(root, d.path, d.line)}")
    if len(needed) > 60:
        p(f"  - …ほか {len(needed) - 60} 件")
    in_skill_already = [d for d, s_, _ in rest if s_]
    p(f"- すでに skill に出る: {len(in_skill_already)} 件 / skill にも docs にも出ない: {len(rest) - len(in_skill_already)} 件"
      "（利用者が定義に書かない部品が大半。skill が頼るものが混ざっていないかだけ見る）")
    p("")

    p("### 2-b. 基準から増えた CLI のサブコマンド・オプション")
    p("")
    now_cmds, now_opts = cli_surface((root / COMMAND_SPECS).read_text(encoding="utf-8"))
    base_text = git(root, "show", f"{base}:{COMMAND_SPECS}")
    base_cmds, base_opts = cli_surface(base_text) if base_text else (set(), set())
    p(f"サブコマンド: {', '.join(sorted(now_cmds))}（基準: {', '.join(sorted(base_cmds)) or '（定義なし）'}）")
    p("")
    for kind, now, old, key in (("サブコマンド", now_cmds, base_cmds, "cmd"), ("オプション", now_opts, base_opts, "opt")):
        new = sorted(now - old)
        p(f"- 増えた{kind}: {len(new)} 件" + ("" if new else "（なし）"))
        for n in new:
            hits = skill.hits(n) if key == "opt" else [h for h in skill.hits(n) if re.search(rf"katachi\s+{re.escape(n)}\b", h[2])]
            p(f"  - `{n}` — skill に出る {len(hits)} か所" + ("  ← skill に無い" if not hits else ""))
        gone = sorted(old - now)
        if gone:
            p(f"- 消えた{kind}: {', '.join('`' + g + '`' for g in gone)}")
            for g in gone:
                out.extend(fmt_hits(root, skill.hits(g), 3, "  "))
    never = [c for c in sorted(now_cmds) if not any(re.search(rf"katachi\s+{re.escape(c)}\b", h[2]) for h in skill.hits(c))]
    p(f"- skill が一度も打たせない（案内しない）サブコマンド: {', '.join('`' + c + '`' for c in never) or '（なし）'}")
    p("")

    p("### 2-c. 実装にある違反の種類で、skill の違反の表に無いもの")
    p("")
    table = (root / SKILL_DIR / "references/fix-violations/README.md").read_text(encoding="utf-8")
    missing = sorted(t for t in labels if f"[{t}]" not in table)
    p(f"- `fix-violations/README.md` に無い `label`: {len(missing)} 件" + ("" if missing else "（なし）"))
    base_labels = impl_labels(root, base)
    for t in missing:
        p(f"  - `[{t}]`" + ("（今回増えた）" if t not in base_labels else "（基準にもあった）"))
    p("")

    # ---- 3. タイミング ----
    p("## 3. タグまでに入れるもの（タイミング）")
    p("")
    p("### 3-a. 基準からの skill のコミット（このリリースに入る skill の変更）")
    p("")
    log = git(root, "log", "--no-merges", "--format=%h %ad %s", "--date=short", f"{base}..HEAD", "--", SKILL_DIR).strip()
    p("```")
    p(log or "（変更なし）")
    p("```")
    if not log:
        p("")
        p("skill に変更が無いのに公開 API が動いている（1-b・2-a・2-b）なら、skill は前の版のまま配られる。")
    unmerged = git(root, "status", "--short", "--", SKILL_DIR).strip()
    if unmerged:
        p("")
        p("**コミットしていない skill の変更がある**（タグには入らない）:")
        p("")
        p("```")
        p(unmerged)
        p("```")
    p("")

    p("### 3-b. skill が張る docs の URL")
    p("")
    slug = frozen_slug(root)
    urls = {}
    for path, lines in skill.lines.items():
        for no, line in enumerate(lines, 1):
            for u in URL.findall(line):
                urls.setdefault(u.rstrip(".,)"), []).append((path, no))
    pages = sorted(urls)
    p(f"URL {len(pages)} 本。docs の今の本文（`{DOCS_ROOT}/`）と、最新の凍結版（`{DOCS_ROOT}/{slug}/`）で引く。"
      "公開サイトの root はリリースのタグの版なので、今回の docs の deploy が通るまでは前の版の中身が出る。")
    p("")
    missing_now, missing_frozen, skipped = [], [], []
    for u in pages:
        path = u[len(SITE):]
        if not path or any(path.startswith(g) or path == g for g in GENERATED_PATHS):
            skipped.append(u)
            continue
        if not docs_page_exists(root, DOCS_ROOT, path):
            missing_now.append(u)
        elif slug and not docs_page_exists(root, f"{DOCS_ROOT}/{slug}", path):
            missing_frozen.append(u)
    p(f"- docs の本文に無いページ（404）: {len(missing_now)} 件" + ("" if missing_now else "（なし）"))
    for u in missing_now:
        p(f"  - {u}  ← {api.file_uri(root, *urls[u][0])}")
    p(f"- 今の docs にだけ在り、最新の凍結版（{slug}）には無いページ（今回の deploy までは 404）: {len(missing_frozen)} 件" + ("" if missing_frozen else "（なし）"))
    for u in missing_frozen:
        p(f"  - {u}  ← {api.file_uri(root, *urls[u][0])}")
    p(f"- 生成物・public/ のページで本文を引けないもの（API リファレンス・llms.txt など）: {len(skipped)} 本。公開サイトでの確認は手順 6 の巡回に任せる")
    p("")

    p("### 3-c. skill が開発版を指していないか")
    p("")
    dev = [(path, no, line.strip()) for path, lines in skill.lines.items() for no, line in enumerate(lines, 1)
           if re.search(r"tbsten\.github\.io/katachi/dev(?:/|\b)|-SNAPSHOT|v?\d+\.\d+-dev\b", line)]
    p(f"- 開発版・SNAPSHOT を指す行: {len(dev)} 件" + ("" if dev else "（なし）"))
    for path, no, text in dev:
        p(f"  - {api.file_uri(root, path, no)}  {text[:140]}")
    p("")

    text = "\n".join(out) + "\n"
    if a.release_dir:
        dest = Path(a.release_dir) / "tmp" / "skill-version-material.md"
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text(text, encoding="utf-8")
        print(f"書きました: {dest}")
    else:
        print(text)


def api_docs_index(root):
    """docs（日本語・英語の本文と README）に名前が単語として出てくる回数を引く関数を返す。"""
    index = api_docs_cache(root)

    def hits(name, member=False):
        n = re.escape(name)
        word = re.compile(rf"(?:\.{n}(?!\w)|(?<![\w.]){n}\s*(?:\(|=(?!=)|\s*\{{))" if member else rf"(?<!\w){n}(?!\w)")
        return [1 for ls in index.values() for l in ls if word.search(l)]

    return hits


def api_docs_cache(root):
    lines = {}
    for pattern in ("docs/src/content/docs/ja/**/*.mdx", "docs/src/content/docs/ja/**/*.md", "README.ja.md"):
        for f in root.glob(pattern):
            rel = f.relative_to(root).as_posix()
            if f.is_file() and not api.is_frozen_doc(rel):
                lines[rel] = f.read_text(encoding="utf-8").split("\n")
    return lines


if __name__ == "__main__":
    main()

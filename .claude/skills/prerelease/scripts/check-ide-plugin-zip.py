#!/usr/bin/env python3
"""リリース前チェックの 10-3（配る IDE プラグインの zip）を、zip を組まずにソースだけで確かめる。

IDE プラグインは Release に添付する zip で配り、プラグインの版（`katachiIntellij`）は katachi の版とは別。
`plugin.xml` の説明文と change-notes は版を直書きしているので、版を上げたときに古いまま残りやすい。
zip の組み立て（`buildPlugin`・`verifyPluginStructure`）は ide-plugin-check.yml と publish.yml が走らせるので、ここでは見ない。

見ること（食い違いは priority 8 の警告として `ide-plugin-zip.md` に書く。直さない）:
  1. build.gradle.kts の version が `katachiIntellij` を読んでいて、publish.yml の添付が `katachi-intellij-plugin-${version}.zip`
     （version は libs.versions.toml の katachiIntellij）の名前で組んだ zip を探している
  2. plugin.xml の description の先頭が Experimental で、zip で配ることが書かれ、書かれた katachi の版が今回の版より新しくない
  3. change-notes の先頭の節が `<katachiIntellij>`（with katachi `<katachi>`）で、版が新しい順に並んでいる
  4. idea-version の since-build が build.gradle.kts にあり、until-build が無い（上限なしは利用者の決定）
  5. 基準（直前のタグ）からプラグインのコードが変わったのに、`katachiIntellij` が基準と同じ（上げ忘れ）

使い方（リポジトリの直下で）:
  python3 .claude/skills/prerelease/scripts/check-ide-plugin-zip.py --release-dir .local/release-v<版>   # <dir>/ide-plugin-zip.md に書く
  python3 .claude/skills/prerelease/scripts/check-ide-plugin-zip.py                                      # 標準出力に出すだけ
  python3 .claude/skills/prerelease/scripts/check-ide-plugin-zip.py --base v0.4.0                        # 基準を指定する

終了コード: 常に 0（食い違いは警告として書く。基準のタグが無いときだけ 2）。標準ライブラリだけ・Gradle は使わない。
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

sys.dont_write_bytecode = True

PLUGIN_XML = "katachi-intellij-plugin/src/main/resources/META-INF/plugin.xml"
# zip に入るコード。preview（renderPreview・verifyPreview）・テスト・SCREENS.md は配らないので、変わっても版は上げない
PLUGIN_CODE = ("katachi-intellij-plugin/src/main", "katachi-intellij-plugin/src/shared")
# build.gradle.kts は配る設定（依存・since-build）と開発用のタスク（preview・verify）が同居する。変わったら版を上げるかを目で決める
PLUGIN_BUILD = "katachi-intellij-plugin/build.gradle.kts"


def git(root, *args):
    r = subprocess.run(["git", *args], cwd=root, capture_output=True, text=True)
    return r.stdout if r.returncode == 0 else None


def toml_version(text, key):
    m = re.search(rf'^{key}\s*=\s*"([^"]+)"', text or "", re.M)
    return m.group(1) if m else None


def vkey(v):
    return tuple(int(x) for x in v.split("."))


def latest_tag(root):
    tags = [t for t in (git(root, "tag", "-l", "v*") or "").split() if re.fullmatch(r"v\d+\.\d+\.\d+", t)]
    return max(tags, key=lambda t: vkey(t[1:])) if tags else None


def section(xml, tag):
    m = re.search(rf"<{tag}><!\[CDATA\[(.*?)\]\]></{tag}>", xml, re.S)
    return m.group(1) if m else ""


def check(root, base=None):
    """(確かめたものの一覧 [(ok, 文)], 警告 [(タイトル, 詳細)])。"""
    root = Path(root)
    toml = (root / "gradle/libs.versions.toml").read_text(encoding="utf-8")
    plugin_v, katachi_v = toml_version(toml, "katachiIntellij"), toml_version(toml, "katachi")
    gradle = (root / "katachi-intellij-plugin/build.gradle.kts").read_text(encoding="utf-8")
    publish = (root / ".github/workflows/publish.yml").read_text(encoding="utf-8")
    xml = (root / PLUGIN_XML).read_text(encoding="utf-8")
    rows, warns = [], []

    def ok(cond, text, title=None, detail=""):
        rows.append((bool(cond), text))
        if not cond:
            warns.append((title or text, detail or text))

    ok(plugin_v and katachi_v, f"プラグインの版 `katachiIntellij` = {plugin_v}、katachi = {katachi_v}", "libs.versions.toml から版を読めない")
    ok("versions.katachiIntellij" in gradle, "build.gradle.kts の version が katachiIntellij を読んでいる",
       "build.gradle.kts の version が katachiIntellij を読んでいない", "zip の名前が katachiIntellij とずれ、publish.yml の添付が失敗する")
    ok("katachi-intellij-plugin/build/distributions/katachi-intellij-plugin-${version}.zip" in publish and "katachiIntellij" in publish,
       "publish.yml が katachi-intellij-plugin-<katachiIntellij>.zip を添付する", "publish.yml の zip の名前が katachiIntellij と合わない")

    desc = section(xml, "description")
    ok(re.match(r"\s*<p><b>Experimental\.</b>", desc), "description の先頭が Experimental", "plugin.xml の description の先頭が Experimental でない")
    ok("zip" in desc and "Install Plugin from Disk" in desc, "description に zip での配り方（Install Plugin from Disk）がある",
       "plugin.xml の description に zip での入れ方が無い")
    if katachi_v:
        newer = sorted({v for v in re.findall(r"\b(\d+\.\d+\.\d+)\b", desc) if vkey(v) > vkey(katachi_v)})
        ok(not newer, "description が今回の katachi より新しい版を挙げていない", "plugin.xml の description が未来の版を挙げている",
           f"今回の katachi は {katachi_v} だが description に {', '.join(newer)} がある")

    notes = section(xml, "change-notes")
    heads = re.findall(r"<p>(\d+\.\d+\.\d+) \(with katachi (\d+\.\d+\.\d+)", notes)
    ok(heads, "change-notes に `<版> (with katachi <版>)` の見出しがある", "plugin.xml の change-notes の見出しが読めない")
    if heads and plugin_v:
        ok(heads[0][0] == plugin_v, f"change-notes の先頭が katachiIntellij {plugin_v}",
           "plugin.xml の change-notes の先頭の版が katachiIntellij と違う", f"先頭は {heads[0][0]}、katachiIntellij は {plugin_v}（版を上げたのに書き足していない）")
        ok(heads[0][1] == katachi_v, f"change-notes の先頭が katachi {katachi_v} と組んである",
           "plugin.xml の change-notes の先頭の katachi の版が今回の版と違う", f"先頭は with katachi {heads[0][1]}、今回は {katachi_v}")
        ok([vkey(h[0]) for h in heads] == sorted((vkey(h[0]) for h in heads), reverse=True), "change-notes が新しい版から並んでいる",
           "plugin.xml の change-notes が新しい順でない")

    since = re.search(r'sinceBuild\s*=\s*"(\d+)"', gradle)
    ok(since, f"since-build が build.gradle.kts にある（{since.group(1) if since else '-'}）", "build.gradle.kts に sinceBuild が無い")
    ok(re.search(r"untilBuild\s*=\s*provider\s*\{\s*null\s*\}", gradle), "until-build が無い（上限なし）",
       "build.gradle.kts の untilBuild が上限なしでなくなった", "上限なしは利用者の決定（変えるなら decisions/ide-plugin.md）")

    base = base or latest_tag(root)
    if base and git(root, "rev-parse", "--verify", base) is not None and plugin_v:
        base_v = toml_version(git(root, "show", f"{base}:gradle/libs.versions.toml"), "katachiIntellij")
        changed = (git(root, "diff", "--stat", base, "HEAD", "--", *PLUGIN_CODE) or "").strip()
        dirty = (git(root, "status", "--porcelain", "--", *PLUGIN_CODE) or "").strip()
        was = f"基準 {base} の katachiIntellij は {base_v}"
        ok(not ((changed or dirty) and base_v == plugin_v), f"プラグインの変更に対して katachiIntellij を上げている（{was}、今 {plugin_v}）",
           "プラグインに変更があるのに katachiIntellij が基準と同じ", f"{was}。上げ忘れなら libs.versions.toml の katachiIntellij を上げて change-notes を書く")
        build_changed = (git(root, "diff", "--stat", base, "HEAD", "--", PLUGIN_BUILD) or "").strip()
        if build_changed and base_v == plugin_v:
            # 配る設定か開発用のタスクかは差分を読んで決める（警告にはしない）
            rows.append((True, f"build.gradle.kts が基準から変わっている。配る設定（依存・since-build）でなく preview・verify などの開発用のタスクだけなら katachiIntellij は上げなくてよい。目視で確かめた: {build_changed.splitlines()[-1].strip()}"))
    return rows, warns


def render(rows, warns):
    lines = ["# 10-3 配る zip（ソースでの確認）", "", "zip の組み立て（buildPlugin・verifyPluginStructure）は CI が見る。ここは版・説明文・change-notes の食い違い。", ""]
    lines += [f"- {'✅' if o else '❌'} {t}" for o, t in rows]
    lines += [""]
    for title, detail in warns:
        lines += [f"### [WARN / priority 8/10] {title}", "", detail, ""]
    if not warns:
        lines += ["食い違いなし（警告 0 件）。", ""]
    return "\n".join(lines)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--release-dir")
    ap.add_argument("--base")
    ap.add_argument("--root", default=".")
    args = ap.parse_args(argv)
    root = Path(args.root).resolve()
    if not (args.base or latest_tag(root)):
        print("vX.Y.Z のタグが無いので基準が決まりません（git fetch --unshallow --tags origin）。--base で渡してください", file=sys.stderr)
        return 2
    rows, warns = check(root, args.base)
    text = render(rows, warns)
    if args.release_dir:
        out = Path(args.release_dir) / "ide-plugin-zip.md"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(text, encoding="utf-8")
        print(f"書きました: {out}")
        print(f"確認 {len(rows)} 件 / 食い違い {len(warns)} 件")
    else:
        print(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())

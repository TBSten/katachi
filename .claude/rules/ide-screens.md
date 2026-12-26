# IDE プラグインの画面の対応表

IDE プラグインの画面（plugin.xml の入口・`DialogWrapper` のダイアログ・通知・ツールウィンドウの新しい状態）を足す・作り直す PR では、[`katachi-intellij-plugin/SCREENS.md`](../../katachi-intellij-plugin/SCREENS.md) の表を見る。

- その画面を絵で見ているものがあるか確かめる。preview のシナリオ（`src/preview`）か、smoke のスクリーンショット（`src/integrationTest` の `bridge.shot(…, "<名前>")`）。無ければ、絵を足すか、表に `未撮影`（撮る方法をメモに）か `なし`（撮らない理由）を書く
- シナリオ・画像を足した・名前を変えた・消したら、表の「見せ方」の列も合わせる
- 「benchmark で分かったら直す」のような TODO と同じで、「あとで絵を撮る」をコードのコメントに残さない。表の `未撮影` が、その記録

表と実物の食い違い（行が無い・載っていないシナリオや画像・理由の無い `なし`）は `python3 .claude/skills/prerelease/scripts/check-ide-screens.py` が出す（CI には入れていない）。
ドキュメントに載せる画像（`katachi-intellij-plugin/screenshots/`）は、リリース前チェックの手順 10-7 が撮り直す。手で撮って置かない。載せたい画面を足すときは、そこの README の表に行を足す。
行の中身が今のコードに合っているかは、リリース前チェック（prerelease の手順 10-6）で見直す。

コンポーネント全体の検証（テスト・サンプル・見本・ベンチ・探索）は [component-coverage.md](component-coverage.md)。この表は IDE の画面の絵の詳細。

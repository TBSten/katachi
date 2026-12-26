# IDE プラグインの画像（ドキュメントに載せる用）

IDE プラグインの画面の画像を、ドキュメントや README にすぐ載せられるように、リポジトリに置いて残す。
画像は**リリース前チェックの手順 10-7 が撮り直す**（毎回のリリースで、その版の見た目に差し替える）。手で撮って置かない。

- 置き場: このディレクトリの `<名前>.png`。名前は下の表の「名前」
- 元の絵は、10-6 の [`SCREENS.md`](../SCREENS.md) と同じ 2 つ
  - `preview:<シナリオ名>` … `./gradlew renderPreview` が `build/preview/<シナリオ名>.png` に描く（Compose の画面）
  - `smoke:<クラス>/<画像名>` … 10-2 の `integrationTest` が `build/integrationTest*/**/screenshots/<画像名>.png` に撮る（実 IDE の画面）
- 「撮った版」は、その画像を最後に撮り直したリリース。まだ置いていないものは `未撮影`
- 数は絞る。ドキュメントに載せる 1 画面 1 枚だけ（全部の画面を残すのは `SCREENS.md` と preview・smoke の仕事）。足すときは、載せたい先（どのページのどの節か）を「写すもの」に書く
- 画像は版ごとに差し替わり、履歴に残る。1 枚 300 KB を超えたら、窓を小さくして撮り直す

撮り直し: `python3 .claude/skills/prerelease/scripts/collect-ide-screenshots.py --collect`（10-2 と `renderPreview` のあとに走らせる）。
表とこのディレクトリの食い違いは、`--collect` なしで走らせると出る。

## 撮るときの注意（今わかっている課題）

CI の smoke で撮ると、そのままではドキュメントに載せにくい点がある（KATACHI-576 のスレッドの気づき）。画像を差し替えるときに直す。

- 窓が小さい（1004×637）。載せたい画面が収まる大きさで撮る
- 無関係な通知（IDE の balloon など）が写る。撮る前に閉じる
- 生成ダイアログは、IDE の窓の画像には写らない（`screenshotDialog` で別に撮る）
- CI には katachi の CLI が無く、`*.katachi.kts` の画面（▶・Run の出力）は撮れない。Mac で撮る
- 文言が英語。日本語の IDE の画像が要るときは、行を足す（名前に `-ja`）

撮り方が変わったとき（FeatureTourSmokeTest のような、載せる画面を順に歩く smoke が入ったとき）は、「元の絵」をそちらの画像名に差し替える。

## 置き場について

置き場は IDE プラグインの下にした。ドキュメントは版ごとの写し（`docs/src/assets/<版>/`）を切るので、そこへ置くと、版を切る前の dev の版に置き場が無い。
ドキュメントを書くときは、ここの画像を `docs/src/assets/<版>/` へコピーして使う（書くのは人。手順 10-7 は docs を触らない）。

## 画像の一覧

| 名前 | 元の絵 | 写すもの | 撮った版 |
|---|---|---|---|
| `tool-window-list` | `preview:list-basic` | ツールウィンドウのテンプレート一覧（検索・templateSet の行） | 未撮影 |
| `tool-window-form` | `preview:form-all-types` | ツールウィンドウの入力欄（型ごとの欄） | 未撮影 |
| `tool-window-result` | `preview:result-success` | 生成が終わったときの結果の一覧 | 未撮影 |
| `tool-window-not-installed` | `preview:empty-not-installed` | katachi が入っていないときの案内 | 未撮影 |
| `generate-dialog` | `smoke:GutterActionsSmokeTest/4-dialog-filled` | ◆ から開く生成ダイアログ（入力済み） | 未撮影 |
| `gutter-role` | `smoke:GutterSmokeTest/1-service-gutter` | Kotlin のソースの ◆ | 未撮影 |
| `gutter-menu` | `smoke:GutterSmokeTest/2-service-gutter-menu` | ◆ の menu（許可元へ飛ぶ・テンプレート・検査を走らせる） | 未撮影 |
| `violation-underline` | `smoke:GutterSmokeTest/3-probe-underline` | 検査の違反の下線 | 未撮影 |
| `violation-banner` | `smoke:GutterActionsSmokeTest/3-banner` | 違反のあるファイルのバナー | 未撮影 |
| `no-role-popup` | `smoke:NoRoleSmokeTest/2-popup` | どの Role にも入らないファイルの、近い Role の popup | 未撮影 |
| `definition-gutter` | `smoke:DefinitionAuthoringSmokeTest/1-service-gutter` | 定義ファイルの Role・テンプレートの ◆ | 未撮影 |
| `definition-error` | `smoke:DefinitionAuthoringSmokeTest/3-mistake` | 定義ファイルの誤りの下線 | 未撮影 |

# 影響コンポーネントごとの検証の網羅

機能を足しても、それを確かめるものを足し忘れたことはどこにも出ない。テスト・サンプル・絵（出力の見本）・ベンチ・探索は、
それぞれ別の表・手順が見ていて（下の「手段ごとの置き場」）、コンポーネントを横に並べて見る場所が無かった。
この表は、**影響コンポーネントごとに、何で確かめているか・何で確かめていないか（理由つき）**を 1 枚に書く。
リリース前チェックの手順 16 が、基準（直前のタグ）から変わったコンポーネントをこの表と突き合わせる。

- 行は [`impact-components.json`](../../../impact-components.json)（台帳。`.github/labels.json` はそこから作る）の `影響:<コンポーネント>` と同じ。**コンポーネントを足したら、この表にも行を足す**（`benchmark/README.md` の対応表も）
- コンポーネントの場所（変更を数えるパス）は `benchmark/README.md` の対応表の「場所」列を使う。ここには書かない
- ベンチは `benchmark/README.md` の対応表、IDE の画面の絵は `katachi-intellij-plugin/SCREENS.md` が正。この表には写さない（手順 16 が読んで並べる）
- 「確認した版」は、その行の 4 つの欄が今のコードに足りているかを最後に見直したリリース。まだ見ていない行は `未確認`

## 欄の書き方

どの欄も、次の 3 つのどれか 1 つで書く。

| 書き方 | 意味 |
|---|---|
| `` `パス` `` を 1 つ以上（`*` が使える） | その手段がある。パスは実在する（`ファイル` でも `ディレクトリ` でもよい） |
| `なし: 理由` | 要らないと決めた。理由を必ず書く |
| `未整備: メモ` | 足りない。足すなら何をどこへ足すかをメモに書く。「理由があって要らない」とは区別する |

| 欄 | 何を書くか |
|---|---|
| テスト | そのコンポーネントのテストの置き場（ユニット・spec・実 IDE のテスト）。手順 16 は、本体を変えたのにここが 1 つも変わっていない行を挙げる |
| サンプル | そのコンポーネントを見せている（動かしている）サンプル。`sample/` の下のディレクトリ |
| 見本 | 出力を目で確かめられるもの（golden・snapshot・生成物・スクリーンショットの表）。出力が文面や JSON で、テストが期待値と比べるだけのものは `なし` |
| 探索 | 手順 13 のチャーター名（`references/exploratory/<名前>.md`）。そのコンポーネントを触るチャーターが無ければ `未整備` |

## 手段ごとの置き場

| 手段 | 正の置き場 | 手順 | 手順 16 の見方 |
|---|---|---|---|
| テスト | この表の「テスト」 | 8（CI と同等のチェック） | 本体の変更とテストの変更を並べる |
| サンプル | この表の「サンプル」、増えた公開宣言は 15 | 15 | 基準から変わったのに、サンプルが見せる行が空の行を挙げる |
| 見本・絵 | この表の「見本」、IDE の画面は `katachi-intellij-plugin/SCREENS.md` | 10-6・6 | `未整備` と、IDE は 10-6 の結果 |
| ベンチ | `benchmark/README.md` の対応表 | 12 | その表の行と「確認した版」 |
| 探索 | この表の「探索」 | 13 | チャーターが無いコンポーネントを挙げる |

## 表

| コンポーネント | テスト | サンプル | 見本 | 探索 | 確認した版 |
|---|---|---|---|---|---|
| core/DSL | `katachi/src/test/kotlin/me/tbsten/katachi/test/dsl`・`katachi/src/test/kotlin/me/tbsten/katachi/test/filecontent`・`katachi/src/test/kotlin/me/tbsten/katachi/test/synthetic` | `sample/jvm`・`sample/android`・`sample/kmp` | `sample/jvm/snapshots` | `core` | v0.5.0 |
| core/検査 | `katachi/src/test/kotlin/me/tbsten/katachi/test/check`・`katachi/src/test/kotlin/me/tbsten/katachi/test/report` | `sample/jvm` | `katachi/src/test/resources/sarif/golden` | `core` | v0.5.0 |
| core/processor API | `katachi/src/test/kotlin/me/tbsten/katachi/test/processor` | `sample/custom-processor` | なし: processor の枠だけで、出力は各 processor の行にある | 未整備: `core` は DSL・検査・katachiResolveRole の分。processor を書く利用者のチャーターは無い | v0.5.0 |
| core/IDE 連携 | `katachi/src/test/kotlin/me/tbsten/katachi/test/ide` | なし: 定義から自動で出る JSON で、利用者は書かない | `katachi/src/test/resources/definition/golden` | 未整備: IDE plugin のチャーター（Mac）が読む側から触るだけで、書き出しの側のチャーターは無い | v0.5.0 |
| core/katachiDocs | `katachi/src/test/kotlin/me/tbsten/katachi/test/docs` | `sample/jvm`・`sample/android`・`sample/kmp`・`sample/custom-processor` | `sample/jvm/docs` | 未整備: 生成したドキュメントを触るチャーターは無い（`docs` は生成物でなくサイトの側） | v0.5.0 |
| core/katachiTemplate | `katachi/src/test/kotlin/me/tbsten/katachi/test/template` | `sample/jvm`・`sample/android`・`sample/kmp` | なし: 出力はコードで、テストが中身を期待値と比べる | 未整備: テンプレートから生成する流れを触るチャーターは無い（IDE plugin の人の回は生成ダイアログ側） | v0.5.0 |
| core/katachiDiff | `katachi/src/test/kotlin/me/tbsten/katachi/test/diff` | `sample/jvm` | `katachi/src/test/resources/diff` | `diff` | v0.5.0 |
| core/katachiResolveRole | `katachi/src/test/kotlin/me/tbsten/katachi/test/resolve` | なし: processor の 1 つで、利用者が写す定義に書くものではない。使い方は KDoc と docs に任せる（利用者判断 2026-12-27） | なし: 答えは Role の名前の文字列で、テストが期待値と比べる | `core` | v0.5.0 |
| konsist | `katachi-konsist/src/test` | `sample/jvm`・`sample/android`・`sample/kmp` | なし: 出力は違反メッセージの文面で、テストが期待値と比べる | `konsist-konture` | v0.5.0 |
| konture | `katachi-konture/src/test` | `sample/custom-processor` | なし: 出力は違反メッセージの文面で、テストが期待値と比べる | `konsist-konture` | v0.5.0 |
| json | `katachi-json/src/test` | 未整備: どのサンプルにも出ない。Kotlin 以外のファイルを検査する見本が、サンプルに 1 つ要る | なし: 出力は違反メッセージの文面で、テストが期待値と比べる | `file-content` | v0.5.0 |
| yaml | `katachi-yaml/src/test` | 未整備: json と同じ（サンプルに出ない） | なし: 出力は違反メッセージの文面で、テストが期待値と比べる | `file-content` | v0.5.0 |
| xml | `katachi-xml/src/test` | 未整備: json と同じ（サンプルに出ない） | なし: 出力は違反メッセージの文面で、テストが期待値と比べる | `file-content` | v0.5.0 |
| markdown | `katachi-markdown/src/test` | 未整備: json と同じ（サンプルに出ない） | なし: 出力は違反メッセージの文面で、テストが期待値と比べる | `file-content` | v0.5.0 |
| Gradle plugin | `katachi-gradle-plugin/src/test` | `sample/jvm`・`sample/android`・`sample/kmp`・`sample/custom-processor` | なし: タスクの出力は文面で、テストが期待値と比べる | `gradle-plugin` | v0.5.0 |
| Actions | なし: action.yml・シェルを GitHub 上で動かすだけで、手元のテストの枠が無い。`.github/workflows/diff-report.yml` が自分のリポジトリで毎 PR 動かす | なし: GitHub 上で動く action で、サンプルの Gradle プロジェクトには載らない | なし: PR コメントの見た目は katachiDiff の見本（Markdown）と同じ | `diff` | v0.5.0 |
| CLI・script | `katachi-script/src/test` | なし: サンプルは CLI を直接呼ばず、Gradle のタスクと README の手順で見せる | なし: 出力はターミナルの文面で、テストと `cli-smoke.yml` が実物を動かして見る | `cli-script` | v0.5.0 |
| IDE plugin/テンプレート生成 | `katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/presentation`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ui`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/dialog`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/newmenu`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/entry`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/data/generate`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/data/placement`・`katachi-intellij-plugin/src/uiTest`・`katachi-intellij-plugin/src/integrationTest/kotlin/me/tbsten/katachi/intellij/ToolWindowSmokeTest.kt` | `sample/jvm` | `katachi-intellij-plugin/SCREENS.md`・`katachi-intellij-plugin/screenshots` | `ide-plugin` | 未確認 |
| IDE plugin/エディタ/ガター | `katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/gutter`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/presentation/gutter`・`katachi-intellij-plugin/src/test/resources/contract/gutter`・`katachi-intellij-plugin/src/integrationTest/kotlin/me/tbsten/katachi/intellij/Gutter*SmokeTest.kt` | `sample/jvm` | `katachi-intellij-plugin/SCREENS.md`・`katachi-intellij-plugin/screenshots` | `ide-plugin` | 未確認 |
| IDE plugin/エディタ/違反 | `katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/sarif`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/rules`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/data/sarif`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/data/baseline`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/presentation/rules`・`katachi-intellij-plugin/src/integrationTest/kotlin/me/tbsten/katachi/intellij/GutterActionsSmokeTest.kt` | `sample/jvm` | `katachi-intellij-plugin/SCREENS.md`・`katachi-intellij-plugin/screenshots` | `ide-plugin` | 未確認 |
| IDE plugin/エディタ/通知 | `katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/notification`・`katachi-intellij-plugin/src/integrationTest/kotlin/me/tbsten/katachi/intellij/NoRoleSmokeTest.kt`・`katachi-intellij-plugin/src/integrationTest/kotlin/me/tbsten/katachi/intellij/EditorEntrySmokeTest.kt` | `sample/jvm` | `katachi-intellij-plugin/SCREENS.md`・`katachi-intellij-plugin/screenshots` | `ide-plugin` | 未確認 |
| IDE plugin/エディタ/定義 | `katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/authoring`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/injection`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/definition`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/data/definition`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/presentation/authoring`・`katachi-intellij-plugin/src/test/resources/contract/authoring`・`katachi-intellij-plugin/src/integrationTest/kotlin/me/tbsten/katachi/intellij/DefinitionAuthoringSmokeTest.kt` | `sample/jvm` | `katachi-intellij-plugin/SCREENS.md`・`katachi-intellij-plugin/screenshots` | `ide-plugin` | 未確認 |
| IDE plugin/script | `katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/script`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/data/script` | `sample/jvm` | `katachi-intellij-plugin/SCREENS.md`・`katachi-intellij-plugin/screenshots` | `ide-plugin` | 未確認 |
| IDE plugin/MCP | `katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/mcp`・`katachi-intellij-plugin/src/test/resources/contract/mcp` | `sample/jvm` | なし: 画面が無い。tool の出力は JSON で、テストが期待値（contract）と比べる | `ide-plugin` | 未確認 |
| IDE plugin/共通 | `katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/ide/*Test.kt`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/model`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/data/json`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/data/detect`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/data/gradle`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/data/load`・`katachi-intellij-plugin/src/test/kotlin/me/tbsten/katachi/intellij/data/watch`・`katachi-intellij-plugin/src/integrationTest/kotlin/me/tbsten/katachi/intellij/PublishedKatachiDefaultSyncSmokeTest.kt` | `sample/jvm` | `katachi-intellij-plugin/SCREENS.md`・`katachi-intellij-plugin/screenshots` | `ide-plugin` | 未確認 |
| skill | `katachi-script/src/test/kotlin/me/tbsten/katachi/test/script/KatachiSkillSpec.kt`・`.github/scripts/test_skill_checklist.py` | なし: 文書で、サンプルは動かさない。実在のプロジェクトへ導入できるかは手順 9-2 が見る | なし: 文書で、絵にならない | なし: 手順 9-2 に統合してある（`references/exploratory.md`） | v0.5.0 |
| docs | `docs/test`・`docs/e2e` | なし: docs はサンプルを参照する側 | なし: 手順 6 が毎回サイトを巡回して撮る（リポジトリには残さない） | `docs` | v0.5.0 |
| CI・開発 (ユーザ影響無し) | `.github/scripts/test_*.py`・`.claude/skills/prerelease/scripts/test_*.py`・`architecture-test/src/test` | なし: 利用者の手元で動かない | なし: 利用者に見せるものでない | なし: 利用者の目線で触る対象でない | v0.5.0 |
| sample | なし: サンプル自身が結合テスト。CI の `checkSample*`（手順 8）が緑になることを見る | `sample` | `sample/jvm/snapshots` | なし: 手順 15 がサンプルを点検する | v0.5.0 |

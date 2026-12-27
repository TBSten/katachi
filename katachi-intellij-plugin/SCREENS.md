# IDE プラグインの画面と、それを見る絵

IDE プラグインの画面は、直したときに「絵で見る」手段が 2 つしかない。

- **preview**: `./gradlew renderPreview`（`verifyPreview`）が、Compose の画面（ツールウィンドウ・生成ダイアログ）を PNG に描く。シナリオは `src/preview`。クラウドでも動く
- **smoke**: `integrationTest`（実 IDE を起動する）が撮るスクリーンショット。ガター・通知・定義ファイルなど、IDE の画面に出るものはこれでしか見られない。1 回 25 分ほどで、CI（`ide-plugin-check`・nightly）か Mac で回す

ドキュメントに載せる画像は、この 2 つから選んで [`screenshots/`](screenshots/README.md) に残し、リリース前に撮り直す（手順 10-7）。

どちらにも載っていない画面は、直しても誰も絵では見ない。画面を足しても絵を足し忘れたことはどこにも出ないので、
「どの画面を・どの絵で見ているか」をここに書き、撮れていないものは理由を書く。**画面（plugin.xml の入口・ダイアログ・通知）を足したら、
絵を足すか、この表に撮らない理由を書く。**

- 行は利用者が目にする画面ごと。「入口」はコードの名前（plugin.xml の `implementation`・`class`・`factoryClass`・`instance`、`DialogWrapper` を継ぐクラス、通知）で、1 行に複数並べてよい
- 「見せ方」は `・` で区切る
  - `preview:<シナリオ名>` … `src/preview` のシナリオ。`*` が使える（`empty-*`）
  - `smoke:<クラス>/<画像名の先頭>` … `src/integrationTest` のテストが撮る画像（`bridge.shot(…, "<名前>")`）
  - `未撮影` … 絵が無い。「理由・メモ」に撮る方法か事情を書く
  - `なし` … 撮らないと決めた。「理由・メモ」に理由を書く
- 「確認した版」は、その行の見せ方が今のコードに足りているかを最後に見直したリリース。まだ見ていない行は `未確認`
- 表と実物が合っているかは `.claude/skills/prerelease/scripts/check-ide-screens.py` が確かめる（リリース前チェックの手順 10-6）。手元では `python3 .claude/skills/prerelease/scripts/check-ide-screens.py`

## 画面の一覧

| 入口 | 画面・状態 | コード | 見せ方 | 理由・メモ | 確認した版 |
|---|---|---|---|---|---|
| `KatachiToolWindowFactory`・`RefreshDefinitionAction` | ツールウィンドウの状態（起動中・読み込み中・空の 5 つ・読み込みの失敗・古い katachi のバナー） | `katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/ui` | `preview:initializing`・`preview:loading-*`・`preview:empty-*`・`preview:error-*`・`preview:banners-over-cached-list`・`preview:banner-katachi-too-old` | | v0.5.0 |
| `KatachiToolWindowFactory` | ツールウィンドウの一覧（テンプレート・templateSet の行・検索・行のメニュー・ハイライト） | `katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/ui` | `preview:list-*`・`preview:nested-groups`・`preview:linked-fields`・`preview:search-outside-selected`・`preview:preview-failed-cause`・`preview:overwrite-footer`・`preview:row-menu-open-definition`・`preview:reveal-*`・`preview:set-*`・`smoke:ToolWindowSmokeTest/1-set-checked` | | v0.5.0 |
| `KatachiToolWindowFactory` | ツールウィンドウの入力欄（型ごとの欄・複数行・エラー・capture・条件つきの欄・候補の popup） | `katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/ui` | `preview:form-*`・`smoke:CaptureCandidatesE2ETest/3-tool-window-ready` | | v0.5.0 |
| `KatachiToolWindowFactory` | 生成中・生成の結果（成功・一部失敗・中断・2 回目の入力） | `katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/ui` | `preview:generating*`・`preview:result-*`・`preview:second-run-*`・`preview:long-names`・`smoke:ToolWindowSmokeTest/2-set-generated` | | v0.5.0 |
| `KatachiGenerateDialog` | 生成ダイアログの入力欄（大きさ・型ごとの欄・複数行・折りたたみ・エラー） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/dialog` | `preview:size-*`・`preview:params-*`・`preview:multiline`・`preview:field-collapsed`・`preview:validation-*`・`smoke:GutterActionsSmokeTest/4-dialog-filled` | | v0.5.0 |
| `KatachiGenerateDialog` | 生成ダイアログのテンプレート・定義の選択と、一覧の案内 | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/dialog` | `preview:definitions-*`・`preview:template-single*`・`preview:select-open-*`・`preview:list-notice-*` | | v0.5.0 |
| `KatachiGenerateDialog` | 生成ダイアログの生成先の案内（作る・上書き・上書きできない・長いパス・拒否） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/dialog` | `preview:notice-*`・`preview:cannot-generate-initial`・`preview:long-path*`・`preview:refused`・`preview:target-placeholder` | | v0.5.0 |
| `KatachiGenerateDialog` | 生成ダイアログの capture 欄（ディレクトリ名の候補・popup） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/dialog` | `preview:capture-*`・`smoke:CaptureCandidatesE2ETest/1-dialog-opened`・`smoke:CaptureCandidatesE2ETest/2-dialog-filled` | | v0.5.0 |
| `KatachiGenerateDialog` | 生成ダイアログの英語・日本語の折り返し | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/dialog` | `preview:english-*`・`preview:japanese-wrap-min` | | v0.5.0 |
| `ConflictDialog` | 生成先にファイルがあるときの「上書き・飛ばす」の質問ダイアログ | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/ConflictDialog.kt` | 未撮影 | Swing の `DialogWrapper` で preview に載らない。ツールウィンドウ側の `generating-conflict` は質問を待つ間の一覧で、ダイアログそのものではない。smoke に、上書きが起きる生成を 1 本足して `screenshotDialog` で撮る | v0.5.0 |
| `KatachiNotifications` | 生成の終わり・読み込みの失敗を知らせる balloon（ツールウィンドウを閉じているとき） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/KatachiNotifications.kt` | 未撮影 | 右下に出る IDE の通知。smoke でツールウィンドウを閉じて生成し、IDE の窓の画像（`shot`）に写す | v0.5.0 |
| `KatachiConfigurable` | Settings › Tools › katachi（テンプレート生成・エディタ・script・MCP・共通の 5 つの組と、組ごとのスイッチ。MCP の組は MCP Server がある IDE だけ） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/KatachiConfigurable.kt` | 未撮影 | `SpikeDriverTest` が Settings を開閉するが katachi のページは撮らない。katachi のページを開いて `shot` する。スイッチを切って組の中が灰色になったところも撮る | 未確認 |
| `KatachiNewGroup` | 右クリック › New › katachi のメニュー | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/newmenu` | 未撮影 | `EditorEntrySmokeTest`・`SpikeDriverTest` がこのメニューを歩くが画像は撮らない。メニューを開いたところで `shot` する | v0.5.0 |
| `GenerateFromTemplateAction` | Search Everywhere の「katachi: Generate from Template」 | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/GenerateFromTemplateAction.kt` | なし | 開いた先は生成ダイアログ（上の行）で、入口の絵は IDE の Search Everywhere の 1 行で katachi の画面ではない | v0.5.0 |
| `KatachiEditorNotificationProvider` | 開いたファイルに合うテンプレートがあるときのエディタ上の通知（View Template・歯車） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/notification` | 未撮影 | `EditorEntrySmokeTest` がこの通知を出して押すが画像は撮らない。出たところで `shot` する（日本語の IDE でも） | v0.5.0 |
| `KatachiDeclarationLineMarkerProvider`・`RunCheckAction` | Kotlin のソースの ◆（許可されていない宣言は赤）と、その menu（題が判定を言い、行は「この宣言 / Role / プロジェクト全体」に分かれる） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/gutter` | `smoke:GutterSmokeTest/1-service-gutter`・`smoke:GutterSmokeTest/2-service-gutter-menu`・`smoke:GutterSmokeTest/4-probe-gutter-menu`・`smoke:GutterSmokeTest/1b-service-gutter-10s-later`・`smoke:GutterSmokeTest/5-service-again`・`smoke:GutterActionsSmokeTest/5-generated`・`smoke:GutterActionsSmokeTest/6-cancelled`・`smoke:PublishedKatachiDefaultSyncSmokeTest/1-service-gutter`・`smoke:ArchModuleNameSmokeTest/1-service-gutter` | | 未確認 |
| `KatachiDeclarationLineMarkerProvider` | クラスのメンバー・package 行・import の ◆（0.5.0 で足した） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/gutter` | 未撮影 | `GutterSmokeTest` の画像のどれかに写っているかは、目で見ないと分からない。メンバー・package 行・import に違反がある写しを作って `shot` する | 未確認 |
| `KatachiFileLineMarkerProvider` | Kotlin 以外のファイル（build.gradle.kts・README・ktFileContent の無い Role のファイル）の ◆ と、Gutter Icons で切る・戻す | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/gutter` | `smoke:GutterSurfacesSmokeTest/1-root-build`・`smoke:GutterSurfacesSmokeTest/2-arch-build`・`smoke:GutterSurfacesSmokeTest/3-readme`・`smoke:GutterSurfacesSmokeTest/4-repository`・`smoke:GutterSurfacesSmokeTest/5-off-`・`smoke:GutterSurfacesSmokeTest/6-on-again-` | | v0.5.0 |
| `KatachiViolationAnnotator` | 検査の違反の下線と、ファイル全体のバナー（「Go to the rule」「Run the check again」） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/gutter/annotator` | `smoke:GutterSmokeTest/3-probe-underline`・`smoke:GutterActionsSmokeTest/1-probe-underline`・`smoke:GutterActionsSmokeTest/2-go-to-the-rule`・`smoke:GutterActionsSmokeTest/3-banner` | | v0.5.0 |
| `KatachiViolationAnnotator` | 違反の下線の quick fix の一覧（Alt+Enter） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/gutter/annotator` | 未撮影 | `GutterActionsSmokeTest` は fix をブリッジから直に押すので、一覧は開かない。Alt+Enter で開いたところで `screenshotPopup` する | v0.5.0 |
| `NoRoleNotificationProvider`・`CopyRoleSuggestionAction` | どの Role にも入らないファイルの通知と、近い Role の popup（Nearby roles…・Role の下書きをコピー） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/notification` | `smoke:NoRoleSmokeTest/1-untracked`・`smoke:NoRoleSmokeTest/2-popup`・`smoke:NoRoleSmokeTest/3-tracked`・`smoke:ArchModuleNameSmokeTest/4-no-role` | 窓が狭いと 1 行目が切れる（KATACHI-576 のスレッドの気づき） | v0.5.0 |
| `DefinitionErrorAnnotator`・`DefinitionErrorNotificationProvider` | 定義ファイルの誤りの下線と、定義モジュールのバナー | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/authoring/errors` | `smoke:DefinitionAuthoringSmokeTest/3-mistake`・`smoke:DefinitionAuthoringSmokeTest/4-mended` | | v0.5.0 |
| `KatachiDefinitionLineMarkerProvider`・`EntryFilesCodeVisionProvider` | 定義ファイルの Role・テンプレートの ◆ と、Code Vision（何ファイルあるか） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/authoring` | `smoke:DefinitionAuthoringSmokeTest/1-service-gutter` | | v0.5.0 |
| `KatachiDefinitionLineMarkerProvider`・`EntryFilesCodeVisionProvider` | 定義ファイルの ◆ の menu と、Code Vision を押して開く一覧の popup | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/authoring` | 未撮影 | どちらも開いたところの画像が無い。`screenshotGutterMenu`・`screenshotPopup` で撮る | v0.5.0 |
| `DefinitionCompletionContributor` | `captureValue("…")`・`template("…")`・`arg("…")` の候補の補完 popup | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/authoring/completion` | 未撮影 | `DefinitionAuthoringSmokeTest` は補完の中身を文字（`describeCompletion`）で確かめるだけで、popup は撮らない。引用符を打って開いた popup を撮る | v0.5.0 |
| `KatachiTemplateInjector` | `.template { }` の中身が Kotlin として色づく | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/injection` | 未撮影 | 色は画像でしか分からない。テンプレートを書いた定義ファイルを開いて `shot` する | v0.5.0 |
| `KatachiLiveTemplateImports` | live template（`katachirole` など）が展開されたところと、Settings › Live Templates の katachi の組 | `katachi-intellij-plugin/src/main/resources/liveTemplates` | 未撮影 | 展開は文字（`uiTest`）で確かめている。展開した直後の定義ファイルと、Settings の一覧を撮る | v0.5.0 |
| `KatachiScriptRunLineMarkerContributor` | `*.katachi.kts` の行頭の ▶ と、押したあとの Run ツールウィンドウの出力 | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/script` | 未撮影 | smoke が無い（`KatachiScriptRunTest` などは文字で確かめる）。katachi の CLI が入った環境で `.katachi.kts` を開いて ▶ を押し、Run の出力まで撮る | v0.5.0 |
| `KatachiScriptNotificationProvider` | CLI が無い・古いときの `*.katachi.kts` の通知（入れ方の案内） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/script` | 未撮影 | smoke が無い。CLI の無い環境で `.katachi.kts` を開いて撮る | v0.5.0 |
| `KatachiScriptDefinitionsProvider` | `*.katachi.kts` の補完（CLI が渡す定義による） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/script` | 未撮影 | smoke が無い。補完の popup を撮る | v0.5.0 |
| `KatachiMcpToolset` | MCP の tool（AI エージェントが検査・生成を呼ぶ） | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/mcp` | なし | 画面が無い。返すものは JSON で、tool の一覧と引数は `KatachiMcpTools.kt` の注釈が正。見せるなら tool の一覧の表（KATACHI-576 のスレッドが作った） | v0.5.0 |

## 画面に出ない入口

| 入口 | 理由 |
|---|---|
| `KatachiFileWatcher` | ファイルの変更を見張るだけ。変わったときの画面は ツールウィンドウの状態の行 |
| `KatachiDraftPackageMacro`・`KatachiDraftImportsMacro`・`KatachiDraftDeclarationsMacro`・`KatachiDraftTailMacro`・`KatachiDraftCaptureMacro`・`KatachiDraftMoreCapturesMacro`・`KatachiDraftTemplateBodyMacro` | live template の変数を埋める部品。画面は live template の行 |
| `DefinitionCompletionConfidence`・`DefinitionTypedHandler` | 補完をいつ出すかの部品。画面は補完の行 |
| `KatachiCodeVisionGroup` | Settings › Code Vision に出る組の名前だけ |
| `KatachiScriptConfigurationType`・`KatachiScriptRunProducer` | ▶ が作る Run 構成の部品。画面は script の行 |

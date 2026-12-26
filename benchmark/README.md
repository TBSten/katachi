# benchmark

katachi の性能を測るモジュール。公開しない。`check` には入らず、CI の `bench-jmh`・`bench-real-project`（push と pull request ごと）と
`gradle-profiler.yml`（週 1）が回す。回し方は [build.gradle.kts](build.gradle.kts) の先頭のコメントにある。

## 対応表: 何を測っていて、何を測らないか

機能を足しても、ベンチを足し忘れたことはどこにも出ない。そこで「どのコンポーネントを、どのベンチで見ているか」をここに書き、
測らないものは理由を書く。**新しい入口・processor・検査の経路を足したら、ベンチを足すか、この表に測らない理由を書く。**

- 行はコンポーネントごと。名前は [`.github/labels.json`](../.github/labels.json) の `影響:<コンポーネント>` と同じにする
- ベンチの書き方: JMH は class 名（`WalkBench`）、実プロジェクトの計測は `realProject:<名前>`、gradle-profiler は `gradle-profiler:<シナリオ>`。無ければ `なし` と書き、理由を書く
- 「確認した版」は、その行を最後に見直したリリース。まだ人が決めていない行は `未確認`
- 表と実物が合っているかは `.github/scripts/check-benchmark-coverage.py` が CI の `check` で確かめる。行ごとの見直しは、リリース前チェック（prerelease の手順 12）でする

| コンポーネント | 入口 | 場所 | ベンチ | 測らない理由 | 確認した版 |
|---|---|---|---|---|---|
| core/DSL | `architecture { }` の定義を layout の行に開く・ファイルを role に結び付ける | `katachi/src/main/kotlin/me/tbsten/katachi/dsl`・`katachi/src/main/kotlin/me/tbsten/katachi/filecontent` | `LayoutEvalBench`・`RoleMatchBench` | | v0.4.0 |
| core/検査 | `validate()`・`assert()` | `katachi/src/main/kotlin/me/tbsten/katachi/check`・`katachi/src/main/kotlin/me/tbsten/katachi/report` | `WalkBench`・`AssertColdBench`・`realProject:nowinandroid`・`gradle-profiler:architectureTest` | | v0.4.0 |
| core/processor API | processor の実行 | `katachi/src/main/kotlin/me/tbsten/katachi/processor` | なし | processor を呼ぶ枠だけで、時間は各 processor の中身と JVM の起動が主。Gradle から呼んだときの待ち時間は `gradle-profiler:katachiDocs` が見る | v0.4.0 |
| core/IDE 連携 | IDE plugin と `katachi lint` が読む定義 JSON の書き出し | `katachi/src/main/kotlin/me/tbsten/katachi/ide` | なし | 定義を 1 回書き出すだけ。JMH の外で、IDE の側のテストは別にある | v0.4.0 |
| core/katachiDocs | `katachiDocs` | `katachi/src/main/kotlin/me/tbsten/katachi/docs` | `gradle-profiler:katachiDocs` | | v0.4.0 |
| core/katachiTemplate | `katachiTemplate` | `katachi/src/main/kotlin/me/tbsten/katachi/template` | なし | 1 回の操作で、待ち時間は JVM の起動が主（`gradle-profiler:katachiDocs` と同じ経路） | v0.4.0 |
| core/katachiDiff | `katachiDiff` | `katachi/src/main/kotlin/me/tbsten/katachi/diff` | なし | 1 PR に 1 回の実行で、時間の大半は git の呼び出し。role への割り当ては walk と同じ索引で、`WalkBench`・`RoleMatchBench` が見ている | v0.4.0 |
| core/katachiResolveRole | `katachiResolveRole` | `katachi/src/main/kotlin/me/tbsten/katachi/resolve` | なし | 1 回きりの問い合わせで、待ち時間は JVM の起動と walk が主。パスを role に結び付けるのは検査と同じ索引で、`WalkBench`・`RoleMatchBench` が見ている | 未確認 |
| konsist | `konsist { }`・`ktFileContent { }`・`FileConstraintCheck()`・`katachiDefinition()` | `katachi-konsist/src/main` | `KonsistScopeBench`・`KtFileContentBench`・`AssertColdBench`・`realProject:nowinandroid` | `katachiDefinition()` は役割を 4 つ宣言するだけで、その制約の評価は `ktFileContent { }` と同じ経路（`KtFileContentBench`） | 未確認 |
| konture | `konture { }` | `katachi-konture/src/main` | `KontureBench`・`AssertColdBench` | | v0.4.0 |
| json | `jsonFileContent { }`・`jsonFileSchema(...)` | `katachi-json/src/main` | なし | 検査は JSON を 1 回読んで木を 1 度なぞるだけ。スキーマを URL で渡したときの待ち時間はネットワークが主で、JMH には載らない。実プロジェクトでの重さは確かめていない | 未確認 |
| yaml | `yamlFileContent { }`・`ymlFileContent { }`・`yamlFileSchema(...)`・`ymlFileSchema(...)` | `katachi-yaml/src/main` | なし | json と同じ。検査は YAML を 1 回読んで木を 1 度なぞるだけで、実プロジェクトでの重さは確かめていない | 未確認 |
| xml | `xmlFileContent { }` | `katachi-xml/src/main` | なし | json と同じ。検査は XML を 1 回読んで木を 1 度なぞるだけで、実プロジェクトでの重さは確かめていない | 未確認 |
| markdown | `markdownFileContent { }`・`mdFileContent { }` | `katachi-markdown/src/main` | なし | json と同じ。検査は Markdown を 1 回読んで見出しの木を 1 度なぞるだけで、実プロジェクトでの重さは確かめていない | 未確認 |
| Gradle plugin | `:architecture-test:test`・`katachi<Key>` のタスク | `katachi-gradle-plugin/src` | `gradle-profiler:architectureTest`・`gradle-profiler:katachiDocs` | | v0.4.0 |
| Actions | `diff-report`・`diff-report-comment` | `diff-report`・`diff-report-comment` | なし | `katachiDiff` を呼んで結果を貼るだけ（core/katachiDiff の行を見る） | v0.4.0 |
| CLI・script | `katachi <サブコマンド>`・`*.katachi.kts` | `katachi-script` | なし | 起動は `kotlin` コマンドのスクリプトのコンパイルと依存の解決が主で、JMH には載らない。`katachi lint` は `./gradlew` で定義を評価するので、待ち時間は Gradle の起動と定義のコンパイルが主で、JSON を 1 回読む lint 自身は測るほどではない（Role の直書きの制約だけは、定義ファイルを PSI で parse する。Role のあるファイルの数だけで、これも測るほどではない）。測るなら別の仕組みが要る | 未確認 |
| IDE plugin/テンプレート生成 | ツールウィンドウ・生成ダイアログ・New › katachi | `katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/presentation`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/ui`・`katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/dialog`・`katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/newmenu`・`katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/entry`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/data/generate`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/data/placement` | なし | JMH の外。IDE の側のテスト（uiTest・integrationTest）が別にある | 未確認 |
| IDE plugin/エディタ/ガター | Role の印と、そのメニュー | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/gutter`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/presentation/gutter` | なし | JMH の外。開いたファイル 1 つぶんの印を引くだけで、IDE の側のテスト（integrationTest の smoke）が別にある | 未確認 |
| IDE plugin/エディタ/違反 | 違反の下線・Run Check・baseline | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/sarif`・`katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/rules`・`katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/gutter/annotator`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/data/sarif`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/data/baseline`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/presentation/rules` | なし | JMH の外。検査そのものは Gradle のタスクで（Gradle plugin の行を見る）、IDE は SARIF を 1 回読むだけ | 未確認 |
| IDE plugin/エディタ/通知 | no role の通知・テンプレートの案内 | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/notification` | なし | JMH の外。開いたファイル 1 つぶんを定義と突き合わせるだけで、IDE の側のテストが別にある | 未確認 |
| IDE plugin/エディタ/定義 | 定義ファイルの補完・定義エラー・印・Code Vision・Live Template | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/authoring`・`katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/injection`・`katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/definition`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/data/definition`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/presentation/authoring` | なし | JMH の外。補完が遅いかどうかは、実 IDE でしか測れない。測るなら別の仕組みが要る | 未確認 |
| IDE plugin/script | `*.katachi.kts` の補完と実行 | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/script`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/data/script` | なし | JMH の外。待ち時間は katachi の CLI の起動が主（CLI・script の行を見る） | 未確認 |
| IDE plugin/MCP | AI エージェント向けの tool | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide/mcp` | なし | JMH の外。読み込み済みの定義を返すだけで、重い tool は Gradle のタスクを呼ぶ | 未確認 |
| IDE plugin/共通 | 定義の読み込み・設定 | `katachi-intellij-plugin/src/main/kotlin/me/tbsten/katachi/intellij/ide`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/model`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/data/json`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/data/detect`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/data/gradle`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/data/load`・`katachi-intellij-plugin/src/shared/kotlin/me/tbsten/katachi/intellij/data/watch` | なし | JMH の外。待ち時間は Gradle の実行が主で（定義の書き出しは core/IDE 連携の行を見る）、定義 JSON を 1 回読むだけ | 未確認 |
| skill | `skills/katachi/` | `skills/katachi` | なし | 文書だけで、実行するコードが無い | v0.4.0 |
| docs | ドキュメントサイト・README | `docs`・`README.md`・`README.ja.md` | なし | katachi の実行時間に関わらない | v0.4.0 |
| CI・開発 (ユーザ影響無し) | workflow・architecture-test・benchmark・`tool/`・`.claude/`・`buildSrc/`・CONTRIBUTING | `.github`・`.claude`・`architecture-test`・`benchmark`・`buildSrc`・`tool`・`CONTRIBUTING.md`・`CONTRIBUTING.ja.md` | なし | 測る側の道具で、利用者の手元では動かない | v0.4.0 |
| sample | サンプル | `sample` | なし | katachi を使う側の例。`sample/jvm` は gradle-profiler が測る土台に使う | v0.4.0 |

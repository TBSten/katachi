# katachi の開発に参加する

katachi 自体を直す人向けの情報。使い方は [README](README.ja.md) と[ドキュメントサイト](https://tbsten.github.io/katachi/ja/)にある。

## 使っているもの

| もの | バージョン |
|---|---|
| Gradle | 9.6.0 |
| Kotlin | 2.4.10（IDE プラグインだけは 2.3.0。自分の catalog に持つ） |
| JDK / toolchain | 17（IDE プラグインだけは 21） |
| kotest | 6.2.5 |

## リポジトリの中身

| 場所 | 内容 |
|---|---|
| `katachi/` / `katachi-konsist/` / `katachi-gradle-plugin/` | 公開する3つのモジュール |
| `architecture-test/` | katachi 自身のアーキテクチャ定義。公開しない |
| `tool/dokka/` | API リファレンスを作る Dokka plugin。公開しない |
| `benchmark/` | JMH のベンチマーク。公開しない。`check` には入らず、`./gradlew :benchmark:jmh` で回す。どのコンポーネントをどのベンチで見ているかは `benchmark/README.md` の対応表 |
| `katachi-intellij-plugin/` | IntelliJ IDEA / Android Studio のプラグイン。独立した Gradle ビルド |
| `sample/` | 独立した Gradle ビルドとして動くサンプル |
| `docs/` | ドキュメントサイト |

## サンプル

`sample/` の下に4つある。それぞれの書き味と実行方法は各 README に、サンプル全体に共通する設計方針とビルド設定は [
`sample/README.md`](sample/README.md) にまとめてある。

| サンプル                                                       | 内容                                                                    |
|----------------------------------------------------------------|-------------------------------------------------------------------------|
| [`sample/jvm`](sample/jvm/README.md)                           | Ktor の最小サーバ                                                       |
| [`sample/android`](sample/android/README.md)                   | マルチモジュールの Android アプリ（Compose / AndroidX の実依存あり）    |
| [`sample/kmp`](sample/kmp/README.md)                           | Android + iOS の KMP プロジェクト（Compose Multiplatform の実依存あり） |
| [`sample/custom-processor`](sample/custom-processor/README.md) | 自分で processor を書くときの見本                                       |

4つとも、プラグインと `gradle()` を使い、`katachiDocs` で生成したドキュメントをコミットしている。`.template { }` と baseline を使っているのは jvm / android / kmp だけ。

## 検査する

```shell
./gradlew check          # 本体の検査。Android SDK も Kotlin/Native も要らない
./gradlew checkSamples   # 全サンプルを、それぞれの wrapper で順に回す
./gradlew checkSampleJvm # 1つだけ回す（Android / KMP のサンプルは Android SDK が要る）
./gradlew checkIdePlugin # IDE プラグインの buildPlugin test verifyPreview（JDK 21 が要る）
```

- サンプルはルートのサブプロジェクトではなく独立したビルドなので、`./gradlew check` には入らない。ルートプロジェクトはソースを持たず、API リファレンスの集約とサンプルを回すタスクだけを持つ
- IDE プラグインも独立したビルドで、`check` にも `checkSamples` にも入らない。初回は IntelliJ Platform の SDK（IDE 一式）をダウンロードする。画面の golden（`verifyPreview`）は macOS で作ったもので、ほかの OS ではバイト単位で一致しない。実 IDE を起動するスモーク（`integrationTest`）は手で回す。手元の IDE に入れて試す zip は `./gradlew buildPlugin -Pkatachi.timestampVersion` で作ると版が `0.2.0-261106_1850` のように日付入りになり、同じ版が入っていて Install Plugin from Disk… に断られることがない
- 本体とサンプルの Kotlin / katachi / kotest / JUnit のバージョンは `gradle/libs.versions.toml` が SSoT（IDE プラグインは独立したビルドで、自分の `katachi-intellij-plugin/gradle/libs.versions.toml` を読む。版だけはルートの `katachi` を読み、リリースの zip は `publish.yml` が GitHub Release に添付する）。サンプルはこれを `libs` として読み、サンプル固有の依存は自分の catalog（`sampleLibs`）に持つ（詳細は [`sample/README.md`](sample/README.md)）
- CI は `.github/workflows/ci.yml`。`main` への push と pull request で、本体と4つのサンプルをそれぞれ別のステップで、ドキュメントサイトのビルドを `docs` ジョブで、IDE プラグインを macOS の別のジョブで回す。同じトリガでベンチマークのジョブ（`bench-jmh`・`bench-real-project`・`bench-store`）も回す。結果の比較はジョブのサマリに出すだけで、遅くなっても落ちない。`bench-store` は `main` のときだけ結果を `gh-pages` の履歴に足す
- `katachi` コマンドの起動確認は `.github/workflows/cli-smoke.yml`。`katachi-script` などが変わった pull request と `main` への push で、Linux と Windows で `bin/katachi`・`bin/katachi.cmd` を本物の `kotlin` で起動し、`--version`・`doctor`・`scaffold` と `*.katachi.kts` を確かめる。Homebrew の formula と Scoop の manifest は見ない（リリースのあとに人が 1 回、`brew install` と `scoop install` で確かめる）。`bin/katachi.cmd` は CRLF の改行で持つ（`.gitattributes`）

## katachi CLI を手元で試す

`katachi` コマンドの中身は `katachi-script` にある。手元で直したものを試すときは、mavenLocal に publish してから、リポジトリ直下に置いた `*.local.main.kts` で読み込む。`*.local.main.kts` は gitignore してあるので、使い捨てのスクリプトを好きなだけ置いてよい。

```shell
./gradlew :katachi:publishToMavenLocal :katachi-script:publishToMavenLocal -Pkatachi.skipSigning
```

```kotlin
// try.local.main.kts
@file:DependsOn("me.tbsten.katachi:katachi-script:0.3.0") // gradle/libs.versions.toml の katachi の版

import me.tbsten.katachi.script.*

val katachi = Katachi(defaultPackage = "com.example.app", lang = ja)

println(commands(katachi.doctor, katachi.scaffold.`test-framework`(kotest)))      // 組み立てたコマンドを表示するだけ
val status = katachi.command("--version").execute()                              // 実際に動かす（同じ JVM の中で走る）
// main(arrayOf("lint", "--help"))                                                // コマンドラインと同じ入口
```

```shell
kotlin try.local.main.kts
```

- `-Pkatachi.skipSigning` を付けないと、GPG 鍵の無い環境では署名のタスクで落ちる
- `@file:DependsOn` は `~/.m2/repository` を最初に見るので、`@file:Repository` は書かなくてよい
- コードを直したら publish し直す。API を変えたのにコンパイルの結果が古いままなら、`kotlin` のスクリプトのキャッシュ（macOS では `~/Library/Caches/main.kts.compiled.cache`）を消す
- `scaffold` を `execute()` すると、カレントディレクトリにファイルができる
- `main(...)` は、コマンドが 0 以外で終わると JVM ごと終了する

## コードを書く

- Kotlin のコードの書き方は [`docs/internal/kotlin/kotlin.md`](docs/internal/kotlin/kotlin.md)、例外とエラーメッセージは [`docs/internal/kotlin/errors.md`](docs/internal/kotlin/errors.md) に従う

## ドキュメントを書く

- ドキュメントサイトは `docs/`（Astro + Starlight）。先にリポジトリ直下で `./gradlew generateApiDocs` を実行して API リファレンス（`docs/public/api-docs/`。gitignore されており、無いとリンクの検査が落ちる）を用意し、`docs` で `pnpm install` してから `pnpm run build` でビルドできる（リンクの検査を含む）
- **日本語が原本で、英語は翻訳。** `docs/src/content/docs/ja/` と `README.ja.md`・`CONTRIBUTING.ja.md` を書き、英語側はそこから訳す。英語側だけに内容を足さない（詳細は [`docs/CLAUDE.md`](docs/CLAUDE.md)）

## 影響範囲を書く

PR・チケット・調査レポートでは、変更の影響範囲を次の形で書く。読む人が「どこに何が起きたか」を一目でつかむための全体のサマリーで、どのファイル・どの Role が何行変わったかは PR に自動で付く katachiDiff のコメントに任せる（本文では繰り返さない）。

```md
### 影響範囲

#### メインの変更

- CLI
  - new: `katachi <file>.katachi.kts` … スクリプトを実行する
- konsist
  - update!: ktFileContent … enum の項目が deny by default に
    - Before: ``allow(enum, `class`, "Color")``
    - After: ``allow(enum, `class`, "Color") { allow(entry, "*") }``

#### 軽微な変更

- core
  - fix: katachiDiff › ignore() の場所 … no role と数えない

#### テスト・動作確認

- script: `KatachiScriptSpec` 13 件（CI）
- IDE plugin: プラットフォームのテストは CI で初めて走る（手元では未確認）
```

3 段で書く: **変更グループ › コンポーネント › 種類: 変更箇所 … 内容**。見出しの深さは置く場所に合わせてよい（PR テンプレートでは `## 影響範囲` から始まり、「テスト・動作確認」だけは `## 影響範囲` と並ぶ `##` にしてある）。

### 変更グループ

3 つとも見出しを残す。中身が無いグループは消さずに「なし」と書く（書き忘れと区別するため）。

| グループ | 入れるもの |
|---|---|
| メインの変更 | その PR・チケットの目的そのもので、利用者が気づく変更。`!` が付く変更は、小さく見えても必ずここに入れる |
| 軽微な変更 | ついでの修正・文言・内部の整理など、利用者がほぼ気づかない変更 |
| テスト・動作確認 | 足したテストと、どこまで確かめたか（手元・CI・未確認） |

### コンポーネント

名前は次の一覧から選ぶ。PR の影響範囲に書ける名前の正は [`.github/scripts/pr.schema.json`](.github/scripts/pr.schema.json) の `component`（core は `core/DSL` のように 2 段目まで、IDE plugin は `IDE plugin/MCP`・`IDE plugin/エディタ/ガター` のように 2 段目まで、エディタの中だけ 3 段目まで）で、この表はその中身と場所の説明（表と schema の食い違いはテストが落とす）。「対象」はチケット名 `種別(対象): 内容` の対象に使う言葉。core の「場所」は `katachi/src/main/kotlin/me/tbsten/katachi/` から見たパッケージ、IDE plugin の「場所」は `katachi-intellij-plugin/src/` の `main`・`shared` の `me/tbsten/katachi/intellij/` から見たパッケージ。

| コンポーネント | 中身 | 場所 | 対象 |
|---|---|---|---|
| core | katachi 本体のライブラリ | `katachi/` | `core` |
| └ DSL | アーキテクチャ定義を書くための API | `dsl/` | `core` |
| 　└ architecture | `architecture { }`・定義の入口 | `dsl/` | `core` |
| 　└ role・group | Role・group・metadata・naming・example | `dsl/` | `core` |
| 　└ layout | `layout { }`・ファイルの選び方・`gradle()`・module | `dsl/`・`dsl/files/`・`dsl/gradle/` | `core` |
| 　└ fileConstraint | ファイルの中身への制約（konsist・konture が乗る土台） | `dsl/` | `core` |
| 　└ template | `.template { }`・template set | `dsl/` | `core` |
| └ 検査 | assert・validate・違反の形・Severity・layout の警告 | `check/` | `core` |
| 　└ baseline | baseline の読み書き・古くなったエントリ | `check/`・`dsl/` | `core` |
| 　└ SARIF | SARIF レポート | `report/` | `core` |
| └ processor API | `ArchitectureProcessor`・processor の引数・組み合わせ・実行 | `processor/` | `core` |
| └ IDE 連携 | IDE plugin が読む定義 JSON | `ide/` | `core` |
| └ built-in processors | katachi が最初から持つ processor | | |
| 　└ katachiDocs | ドキュメント生成 | `docs/` | `core` |
| 　└ katachiTemplate | テンプレートからのコード生成 | `template/` | `core` |
| 　└ katachiDiff | 差分レポート・PR コメント | `diff/` | `diff` |
| 　└ katachiResolveRole | パスに合致する Role の問い合わせ | `resolve/` | `core` |
| konsist | `ktFileContent`・`konsist { }` | `katachi-konsist/` | `konsist` |
| konture | `konture { }` | `katachi-konture/` | `konture` |
| json | `jsonFileContent { }`・`jsonFileSchema(...)` | `katachi-json/` | `json` |
| yaml | `yamlFileContent { }`・`yamlFileSchema(...)` | `katachi-yaml/` | `yaml` |
| xml | `xmlFileContent { }` | `katachi-xml/` | `xml` |
| markdown | `markdownFileContent { }` | `katachi-markdown/` | `markdown` |
| Gradle plugin | タスク・`katachi { }` | `katachi-gradle-plugin/` | `gradle` |
| Actions | 利用者が `uses:` で呼ぶ GitHub Action（`diff-report`・`diff-report-comment`） | `diff-report/`・`diff-report-comment/` | `action` |
| CLI | `katachi` コマンド・brew | `katachi-script/cli/` | `cli` |
| script | `*.main.kts` / `*.katachi.kts` の DSL | `katachi-script/src/` | `script` |
| IDE plugin | IntelliJ IDEA・Android Studio の plugin | `katachi-intellij-plugin/` | `ide` |
| └ テンプレート生成 | ツールウィンドウ・生成ダイアログ・New › katachi | `presentation/` の直下・`ui/`・`ide/dialog/`・`ide/newmenu/`・`ide/entry/`・`data/generate/`・`data/placement/` | `ide` |
| └ エディタ | Kotlin のファイルを開いたエディタに出るもの・働くもの | | |
| 　└ ガター | Role の印（行番号の横のアイコン）と、そのメニュー | `ide/gutter/`・`presentation/gutter/` | `ide` |
| 　└ 違反 | 違反の下線と印・Run Check・baseline | `ide/sarif/`・`ide/rules/`・`ide/gutter/annotator/`・`data/sarif/`・`data/baseline/`・`presentation/rules/` | `ide` |
| 　└ 通知 | エディタの上に出る案内（no role の通知・「このファイルに合うテンプレートがある」） | `ide/notification/` | `ide` |
| 　└ 定義 | アーキテクチャ定義のファイルで働くもの（補完・定義エラー・Role の印・Code Vision・Live Template） | `ide/authoring/`・`ide/injection/`・`ide/definition/`・`data/definition/`・`presentation/authoring/` | `ide` |
| └ script | `*.katachi.kts` の補完と ▶ での実行 | `ide/script/`・`data/script/` | `ide` |
| └ MCP | AI エージェント向けの MCP の tool | `ide/mcp/` | `ide` |
| └ 共通 | 定義の読み込み（モジュールの検出・Gradle の実行・定義 JSON・自動再読み込み）・設定・plugin 全体（版・対応する IDE） | `ide/` の直下・`model/`・`data/json/`・`data/detect/`・`data/gradle/`・`data/load/`・`data/watch/` | `ide` |
| skill | 利用者が `gh skill install TBSten/katachi katachi` で入れる Agent Skill（導入・定義の追加と更新・違反の直し方） | `skills/katachi/` | `skill` |
| docs | ドキュメントサイト・README | `docs/`・`README*.md` | `docs` |
| CI・開発 (ユーザ影響無し) | workflow・PR テンプレート・CONTRIBUTING・architecture-test・benchmark・`tool/`（利用者に配る action は含まない。Actions へ） | `.github/`・`architecture-test/`・`benchmark/`・`tool/` ほか | `ci` |
| sample | サンプル | `sample/` | `sample` |

katachiDocs・katachiTemplate・katachiDiff・katachiResolveRole は core の中の processor なので、コンポーネントとしては core に入れる。core の中の部品は、一覧のいちばん内側の名前を箇所の頭に「›」でつないで書く（例: core の下に `update: katachiDiff › Importance … 基準値 400 行で測る`。`DSL › layout ›` のように外側からたどらなくてよい）。

IDE plugin は、機能ごとの 8 個（テンプレート生成・エディタ/ガター・エディタ/違反・エディタ/通知・エディタ/定義・script・MCP・共通）から選ぶ。「IDE plugin」「エディタ」だけでは書かない。エディタの 4 つは、どのファイルのどこに出るかで選ぶ（違反の印は ガター でなく 違反、定義ファイルに出るものは 定義）。IDE plugin の script は `*.katachi.kts` を IDE で書く・動かす側で、DSL そのものは script。debug メニュー・preview・テストのように利用者に出ないものは CI・開発 (ユーザ影響無し)。

### 変更の種類

種類の正も [`pr.schema.json`](.github/scripts/pr.schema.json) の `kind`。

| 種類 | 意味 | 例 |
|---|---|---|
| `new` | 新しくできたこと | CLI / `new: hoge コマンド` |
| `update` | 今ある機能の見た目・挙動・既定値が変わる | core / `update: katachiDiff › Importance … 基準値 400 行で測る` |
| `fix` | バグを直した。正しい挙動に戻るだけ | core / `fix: katachiDiff › ignore() の場所 … no role と数えない` |
| `delete` | 機能・API を消した | core / `delete: layout › .module { } … 非推奨 API を削除` |

利用者のコードや定義を書き換えないとコンパイルが通らない・検査が赤くなる変更は、種類の後ろに `!` を付け（`update!`・`delete!` など）、すぐ下に Before / After を必ず書く。書いた Before / After はそのままリリースノートの移行手順に使う。

### 書く場所

| 場所 | 書き方 |
|---|---|
| PR 本文 | チケット（と関連 PR）の後ろに 3 段の全部（[PR テンプレート](.github/pull_request_template.md)の枠を埋める）。[`.github/scripts/pr.py`](.github/scripts/pr.py) で出すと、[schema](.github/scripts/pr.schema.json) の形の JSON からこの枠・バッジ・影響ラベルを組み立てる。何をしたかの詳しい説明はその後ろに |
| チケット | 起票時は予定の影響範囲を「実装内容概要」に。マージ後は PR から「成果」に写す |
| 調査レポート | 案ごとに「この案を採ったときの影響範囲」を同じ形で並べて比べる |
| チャットの報告 | 1 行に縮める（例: `影響: CLI new / IDE plugin/MCP new×2 / konsist update!`） |

リリースノートは、PR の影響範囲を集めて `!` → 破壊的変更、`new` → 新機能、`update` → 変更点、`fix` → 修正、とコンポーネントごとに並べれば作れる。

## PR のラベル

PR には `影響:〜` と `規模:〜` のラベルを付ける。PR の一覧で中身と大きさをつかみ、コンポーネントで絞り込むため。`影響:〜` の名前・色・説明の正は、リポジトリ直下の [`impact-components.json`](impact-components.json)（影響コンポーネントの台帳）1 か所。`python3 .github/scripts/pr.py generate` が [`.github/labels.json`](.github/labels.json)・`pr.schema.json` の component・バッジを作り、古ければテストが落ちる。`規模:〜`・`レビュー:〜` は手書きの `.github/labels.extra.json`。main で `labels.json` が変わると [PR labels](.github/workflows/pr-labels.yml) の workflow が GitHub に反映する。

| ラベル | 付ける人 | 付け方 |
|---|---|---|
| `影響:<コンポーネント>` | PR を出す人（エージェントも） | 影響範囲の「メインの変更」に書いたコンポーネントごとに 1 つ。複数付けてよい |
| `規模:小`・`規模:中`・`規模:大` | workflow | push のたびに、数えた変更行数から 1 つだけ付け直す。手で付けなくてよい |
| `レビュー:不要`・`レビュー:必要` | workflow（[Review level label](.github/workflows/review-level-label.yml)） | push のたびに `katachiReviewLevel` の判定から 1 つだけ付け直す。ラベルを付けるだけで、承認もマージもしない。手で付けなくてよい |

### 影響ラベル

コンポーネント名は「影響範囲を書く」の一覧から選ぶ。Notion のチケットの「影響コンポーネント」列と同じ名前。

- core は 2 段目まで書く（`影響:core/DSL`・`影響:core/検査`・`影響:core/processor API`・`影響:core/IDE 連携`・`影響:core/katachiDocs`・`影響:core/katachiTemplate`・`影響:core/katachiDiff`・`影響:core/katachiResolveRole`）
- IDE plugin も 2 段目まで、エディタの中だけ 3 段目まで書く（`影響:IDE plugin/テンプレート生成`・`影響:IDE plugin/エディタ/ガター`・`影響:IDE plugin/エディタ/違反`・`影響:IDE plugin/エディタ/通知`・`影響:IDE plugin/エディタ/定義`・`影響:IDE plugin/script`・`影響:IDE plugin/MCP`・`影響:IDE plugin/共通`）。分ける前の `影響:IDE plugin` は過去の PR に付いたまま残し、新しい PR には付けない
- core の中のさらに内側の部品は 2 段目に丸める（layout・role・group・fileConstraint・template → `影響:core/DSL`、baseline・SARIF → `影響:core/検査`）
- CLI と script は 1 つのラベル（`影響:CLI・script`）
- 「軽微な変更」「テスト・動作確認」にだけ出るコンポーネントには付けない（利用者がほぼ気づかない変更なので）
- 影響範囲を書き直したら、ラベルも合わせる

例: メインの変更が `konsist` と `CLI` なら `影響:konsist`・`影響:CLI・script`。

### 規模ラベル

| ラベル | 数えた変更行数（追加 + 削除） |
|---|---|
| `規模:小` | 100 行未満 |
| `規模:中` | 100〜499 行 |
| `規模:大` | 500 行以上 |

レビューで 1 行ずつ読まないファイルは数えない: テスト（`src/test/`・`src/jvmTest/`・`src/testFixtures/`・`test/`・`e2e/`・`*.test.ts`・`test_*.py` など）、スナップショット・golden、画像・動画・フォント、lock・Gradle wrapper、英訳（docs の英語ページ・`README.md`・`CONTRIBUTING.md`・`skills/katachi/assets/en/`）、版ごとに凍結した docs の写し（`docs/src/content/docs/0.3/` など）。正は [`.github/scripts/pr-labels.py`](.github/scripts/pr-labels.py)。

fork からの PR には workflow がラベルを付けられないので、メンテナーが付ける。

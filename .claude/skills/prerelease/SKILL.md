---
name: katachi:prerelease
description: >-
  (katachi) リリース前の準備。
---

- @./prerelease-check-list.md を .local/release-v0.0.0/prerelease-check-list.md にコピーし適宜記載していく。
    - コピーは「1. 前提チェック」の `prepare.py` が、版の欄を埋めて行う（既にあれば上書きしない）。
    - 警告すべきことがあれば memo の details tag 内に記載する。警告すべきことがないのなら雑な警告は出さないように心がける。
- 並列な subagent に以下のタスクを任せる。prerelease-check-list.md は subagent ではなくオーケストレータであるあなたが記入する。
    - subagent は終了時の報告内容に警告内容を含めさせるようにする。
- 警告は以下の形式で報告する。
    ```md
    ### [WARN / priority 10/10] {警告内容タイトル}

    {警告内容詳細}
    ```
- 手順ごとの詳細は `references/` にある。手順を始める前に（subagent に任せるなら、その subagent に）該当のファイルを読ませる。

## 骨組み（workflow.py）— 全手順を飛ばさず通す

手順の順序・待ち・排他・完了の条件は、AI の記憶ではなく script が持つ（KATACHI-581）。**回すのは `workflow.py`**（[references/workflow.md](references/workflow.md)）。
どの手順も、`done`・`record`・`skip`（理由つき）のどれかで終わらせない限り、`report` が通らない。手順の一覧（id・種別・待ち・排他・成果物・読むもの）は
`scripts/workflow_steps.py` が唯一の置き場で、この SKILL.md・チェックリストとの食い違いは `workflow.py lint`（CI でも走る）が出す。

```mermaid
flowchart LR
    S["start<br/>前提チェック・状態ファイル"] --> N["next / status<br/>いま始められるもの"]
    N --> R["run --scripts<br/>script・材料を、排他を守って全部"]
    N --> B["brief &lt;id&gt;<br/>AI への依頼書"]
    R --> B
    B --> A["AI が判断して成果物を書く<br/>（subagent・オーケストレータ）"]
    A --> D["done &lt;id&gt;<br/>成果物の形を検査"]
    N --> H["handoff<br/>Mac へ依頼書"] --> M["record &lt;id&gt;<br/>Mac の結果を写す"]
    D & R & M & K["skip &lt;id&gt; --reason"] --> N
    N -- "全部終わった" --> P["report --summary<br/>7 の報告を決まった形で"]
```

| 種別   | 意味 | `workflow.py` の動き |
|--------|------|----------------------|
| script | 判断がいらない。終了コードで通った・落ちたが決まる | `run` が走らせ、そのまま done / failed（落ちたら priority の警告になる） |
| hybrid | script が材料を作り、AI が材料を読んで判断する | `run` が材料を作り（ran）、`brief` → AI → `done` |
| ai     | 材料の script が無い（skill・subagent に任せる） | `brief` → AI → `done` |

- **AI がやるのは 3 つだけ**: `brief` の依頼書どおりに判断して成果物（`*.md`）を書く、チェックリストの `{TODO}` を埋める、`TODO.html` を作る。
  順序・待ち・Gradle の排他・ログ・警告の集計・報告の形・`index.html` は script がやる
- 成果物の警告は `### [WARN / priority N/10] タイトル` の形だけ。`done` が形を検査し、`report` が priority 7 以上を「重要な警告」に集める
- 落ちた script は priority 10（6-1 は 8）の警告として自動で重要な警告に載る。材料が出なかっただけ（hybrid の失敗）は警告にならず、直して再実行するか `skip`
- Mac だけの手順（10-1・10-2・10-5・10-7・9-2）は、クラウドでは `handoff` で依頼書を作り、結果を `record` で写す。クラウドでは待たずに先へ進む

```mermaid
flowchart LR
    P["1. 前提チェック<br/>prepare.py"] -- " STOP " --> Ask["中断してユーザに確認<br/>（--force で再開）"]
    P --> T["2. 翻訳同期<br/>translate-ja-en"]
    P --> V["3. 公開範囲<br/>list-public-api.py"]
    P --> R["4. リリースノート<br/>release-note-material.py"]
    P --> D["5. 実装とドキュメント<br/>check-docs-against-impl"]
    P --> CI["8. CI と同等のチェック<br/>run-ci-checks.py"]
    P --> DR["11. ドキュメントのルール適合<br/>チェックリスト → ページ群ごとに照合"]
    P --> TX["10-4. IDE プラグインの文言の日英<br/>list-ide-plugin-texts.py"]
    P --> BM["12. benchmark の棚卸し<br/>check-benchmark.py"]
    P --> IS["10-6. IDE の画面の網羅率<br/>check-ide-screens.py"]
    P --> SV["14. skill の版チェック<br/>check-skill-version.py"]
    P --> SC["15. サンプルの点検<br/>check-sample-coverage.py"]
    P --> ZP["10-3. 配る zip<br/>check-ide-plugin-zip.py"]
    V --> V1["public"] & V2["@InternalKatachiApi"] & V3["@ExperimentalKatachiApi"]
    T --> B["6-1. ビルドと配信<br/>generateApiDocs → pnpm build → pnpm preview"]
    B --> C1["6. 巡回 en"] & C2["6. 巡回 ja"] & C3["6. 巡回 api-docs"]
    CI --> N["10-1. IDE プラグインの nightly 相当<br/>run-ide-plugin-nightly.py"]
    N --> E2["10-2. IDE プラグインの E2E<br/>run-ide-plugin-e2e.py"]
    E2 --> AS["10-5. Android Studio での E2E<br/>run-ide-plugin-e2e.py --android-studio"]
    AS -- " Gradle を空ける " --> D & B
    B -- " Gradle を空ける " --> IK["9-1. インストールキット<br/>build-katachi-cli.sh → check-install-kit.sh"]
    IK --> IE["9-2. 統合テスト<br/>手順書どおりに導入 ja / en<br/>＋手順書のレビュー"]
    IK --> SE["9-3. skill を弱いモデルで測る<br/>skill-eval.py"]
    IK --> EX["13. 探索的検証<br/>コンポーネント別チャーター（並列）"]
    V1 & V2 & V3 & R & D & DR & TX & BM & IS & SV & SC & ZP & C1 & C2 & C3 & CI & N & E2 & AS & IE & SE & EX --> Rep["7. 報告"]
```

- 上の図の矢印と次の「待ち・排他」は `workflow_steps.py` の `needs`（done になってから）・`after`（終わってから。失敗・スキップ・Mac に預けたでもよい）・
  `locks` になっている。`workflow.py next` が、いま始められるものだけを出す。理由:
  - 1 が通ったら、2・3・4・5・8・10-3・10-4・10-6・11・12・14・15 を並列に始める。3 と 6 の中は、区分ごとの subagent をさらに並列にする
  - **Gradle を使う作業は同時に 1 つだけ**（`locks`。8、10-1、10-2、10-5、9、6-1 の `generateApiDocs`、5 のサンプルを動かす作業。同じ `katachi/build/` を取り合う。
    9 の `publishToMavenLocal` もリポジトリのビルド）。`run` は走らせる前に `pgrep -f GradleWrapperMain` で確かめる。10-2・10-5 は実 IDE のウィンドウを開くぶん、
    画面を使う作業とも重ねない
  - 8 は長い（10〜20 分）。8 のあとに 10-1（約 30〜35 分）、10-2（実 IDE の smoke。1 クラスずつ数分〜15 分）、10-5（Android Studio。初回は約 1.5 GB のダウンロード）の順。
    6-1 と 5 のサンプルを動かす作業は 10-5 のあと。9 は 6-1 の `generateApiDocs` のあと（巡回を先に始めたいので 6-1 が先）
  - 6 は 2 を待つ（英語のページを訳し直してからビルドしないと、古い英語を巡回する）。5 は日本語の原本だけを見るので 2 を待たない
  - 9-2 は 6-1 の配信を配信元に使うので、9-2 が終わるまで配信を止めない（`report` が止める）
  - 13 と 9-3 は 9-1 が終わってから（9-1 の配布物が入口）。入口が配布物だけでリポジトリの `build/` を使わないので、9-2 と重ねてよい。13 はチャーターごとの subagent を並列に起こす
    （クラウドの 7 つ。IDE plugin は Mac で人が触る回で、観点カードを TODO.html に載せる。詳細は [references/exploratory.md](references/exploratory.md)）。
    9-3 の claude の分はクラウドでも測れ、codex・agy の分は手元の機械（Mac）で 1 本ずつ（[references/skill-eval.md](references/skill-eval.md)）
  - 10-3・10-4・10-6・12・14・15 は Gradle を使わず数秒〜30 秒で材料が出て、ファイルを書き換えないので、どの手順とも重ねてよい。判断は、10-6・12 はオーケストレータが自分で、
    14 はオーケストレータか区分ごとの subagent（sonnet）、15 は新しい機能の分をオーケストレータ（割れるなら opus 1 体）・見本としての分をサンプルごとの subagent（sonnet）4 体。
    skill（14）とサンプル（15）の直しは**タグより前にマージ**する（利用者が入れる・写すものなので、リリースの版に合わせて出す）。10-6 の B-4（10-2 が撮った画像との突き合わせ）は
    10-2 が終わってからもう一度走らせる（`refresh_after`。古い材料は `status` が教え、`report` が止める）
  - 11 は Gradle を使わず日本語の原本だけを読むので、2 を待たず、Gradle を使う作業とも重ねてよい（subagent が主）
  - 7 は、ほかの全部が終わってから（`report` が確かめる）。チェックリストは各 subagent が返るたびにオーケストレータが書く。script の手順（8・10-1・10-2・10-5・9-1）は
    subagent を起こさず `workflow.py run` で走らせてよい

## 過去の判断（decisions/）— 同じことを二度聞かない

前の回で利用者が「直さない」「このまま」「後で」「こういう方針で」と答えた指摘は、[decisions/](decisions/README.md) に溜まっている。
**警告・TODO を出す前に必ず照らし、同じものは出し直さない。**利用者に同じことを二度聞くのは、このチェックの失敗として扱う。

- 1 の `prepare.py` が判断の件数と問題（`quote` が見つからない＝箇所が書き換わった、など）を出す。問題はチェックリストの 1 の memo に書く。
- 手順を始めるとき（subagent に任せるならその subagent に）、[decisions/README.md](decisions/README.md) の表の「読む手順」のファイルと、
  README の「照らし方」を渡す。手順 3 は `api.md`、5・6・11 は `docs.md`、9 は `install.md`、10 は `ide-plugin.md`、
  8・9・10 の失敗は `environment.md`、12 は `benchmark.md`、13 は `process.md`、14 は `install.md` と `process.md`、15 は `process.md`（探索の発見の判断は `file: exploratory:<チャーター>`、サンプルの判断は `file: sample/<サンプル>/…` で書く）、オーケストレータは `process.md`。
- 同じものは警告にせず、結果の末尾の「過去の判断どおり（n 件）」に見出しだけ並べる（`<details>`）。チェックリストにも件数を書く。
- 前提が変わったもの（`revisit` の条件を満たした・中身が重くなった・箇所が書き換わった）は「見直し候補」にして、TODO.html の
  「2. 判断してほしい」に前の判断と一緒に載せる。
- 手順 11 の指摘を Review に登録する前に `decisions.py match <review.md> --drop` で同じものを外す（[references/docs-rules.md](references/docs-rules.md)）。
- Review に登録する指摘には、1 件ごとに `- impact: あり|なし`（ユーザ影響の有無）と `- recommend:`（popup の選択肢ごとの推奨度 0〜10）を書く
  （decisions/process.md の方針。基準は [references/docs-rules.md](references/docs-rules.md) の「Review に登録する」）。登録したら `cli.mjs review check` の問題・注意を 0 件にする。
- 利用者が答えたら、**その回のうちに** decisions/ に書き足す（TODO.html の「5. 決定済み」に移すのと同じタイミング）。Review の popup の
  「直さない」と、人が足した選択肢のうち decision の付いたもの（`cli.mjs review actions` で一覧）は `decisions.py record-review` で写してから
  `review remove` する。decision の無い選択肢は `review actions` の `agent` どおりに扱う。書き足した判断は修正 PR に入れる（無ければ記録だけの PR）。

## 作業場所の置き方

`.local/release-v<版>/` の直下には**人が読む成果物だけ**を置く。

| 直下に置くもの                   | 書く手順 |
|----------------------------------|----------|
| `prerelease-check-list.md`       | 1（写す）・オーケストレータ |
| `visibility-check.md`            | 3        |
| `release-note.md`                | 4        |
| `docs-vs-impl.md`                | 5        |
| `site-crawl.md`・`screenshots/`  | 6        |
| `docs-rules.md`                  | 11       |
| `ci-checks.md`                   | 8        |
| `ide-plugin-nightly.md`          | 10-1     |
| `ide-plugin-e2e.md`              | 10-2     |
| `ide-plugin-zip.md`              | 10-3     |
| `ide-plugin-texts.md`            | 10-4     |
| `ide-plugin-android-studio.md`   | 10-5     |
| `ide-plugin-screens.md`          | 10-6     |
| `ide-plugin-screenshots.md`      | 10-7     |
| `install-kit.md`                 | 9-1      |
| `install-e2e.md`                 | 9-2      |
| `skill-eval.md`                  | 9-3      |
| `benchmark.md`                   | 12       |
| `skill-version.md`               | 14       |
| `sample-coverage.md`             | 15       |
| `component-coverage.md`          | 16       |
| `exploratory-<コンポーネント>.md` | 13       |
| `TODO.html`                      | 途中から・オーケストレータ（利用者がやること・決めることだけ） |
| `index.html`                     | 7（結果をひとまとめにしたもの） |

ログ・材料・中間ファイルはすべて `.local/release-v<版>/tmp/` の下に置く。`workflow.py` の状態・ログ・依頼書は `tmp/workflow/`（`state.json`・`<id>.log`・
`briefs/<id>.md`・`handoff-mac.md`・`final-report.md`）。例: `tmp/release-note-material.txt`、
`tmp/ci-checks/`（コマンドごとのログ）、`tmp/ide-plugin-nightly/`（uiTest のログ）、`tmp/ide-plugin-e2e/`
（integrationTest のログ）、`tmp/ide-plugin-android-studio/`（integrationTestAndroidStudio のログ）、`tmp/ide-screens-material.md`（10-6 の材料）、`tmp/install-kit/`（fixture とログ）、`tmp/docs-rules/`（ルールのチェックリストと `part-*.md`）、`tmp/ide-plugin-texts.md`（10-4 の材料）、`tmp/exploratory/<コンポーネント>/`（13 の作業用ディレクトリ・ログ）、`tmp/skill-version-material.md`（14 の材料）、`tmp/sample-coverage-material.md`（15 の材料）、`tmp/component-coverage-material.md`（16 の材料）、`tmp/pages-<区分>.txt`、`tmp/crawl/`
（巡回の生データ）、`tmp/logs/`（pnpm や gradle のログ）、`tmp/visibility-<区分>.md`（区分ごとの一覧）、subagent の
`part-*.md` などの下書き。subagent に任せるときも、この置き場所を渡す。

## 1. 前提チェック

`workflow.py start`（中で `prepare.py` を走らせ、状態ファイルを作る）で今回の版と公開済みの直前の版を比べ、上がっていなければ `STOP` で止まる（ユーザに確認し、`start --force` で再開）。
通れば `.local/release-v<版>/` を作ってチェックリストを写す。以降の `<基準>` は出力の「基準（直前のタグ）」。
出力の「過去の判断」の行（件数・問題・見直す条件）をチェックリストの 1 に写す（上の「過去の判断」）。
詳細: [references/prepare.md](references/prepare.md)

## 2. 日本語ドキュメントを 英語ドキュメントへ翻訳同期する

- translate-ja-en skill を実行する。

## 3. 公開範囲（可視性）のチェック

`list-public-api.py` で公開 API を3区分（public / `@InternalKatachiApi` / `@ExperimentalKatachiApi`）に全件列挙し、
区分ごとの subagent に妥当かを判断させる（直させない）。結果は `visibility-check.md`。
詳細: [references/visibility.md](references/visibility.md)

## 4. リリースノート作成

`release-note-material.py` で直前のタグからのコミットを材料に出し（`tmp/` へ）、利用者への影響を中心に `release-note.md` を書く。
**英語で書き**（GitHub Releases にそのまま貼る）、`# …` の見出しは書かずに本文の先頭に版を固定した badge を並べ、新機能の詳細・移行表・Also は `<details>` に畳む。
詳細: [references/release-note.md](references/release-note.md)

## 5. 実際の実装・挙動 と ドキュメント に不整合がないかチェック

check-docs-against-impl skill を直前のタグを基準に走らせ、結果を `docs-vs-impl.md` にまとめさせる。
詳細: [references/docs-vs-impl.md](references/docs-vs-impl.md)

## 6. ドキュメントサイトと API リファレンスを Playwright で巡回する

`generateApiDocs` → `pnpm run build` → `pnpm preview` で配信し（6-1）、区分（en / ja / api-docs）ごとの subagent に
Playwright で全ページを巡回させる（直させない）。結果は `site-crawl.md` と `screenshots/`。
詳細: [references/site-crawl.md](references/site-crawl.md)

## 8. CI と同等のチェック

`run-ci-checks.py` で ci.yml の `run:` を手元で順に走らせる。オーケストレータが自分で走らせてよい。1つでも落ちたら
priority 10 の警告。結果は `ci-checks.md`、ログは `tmp/ci-checks/`。
詳細: [references/ci-checks.md](references/ci-checks.md)

## 10. IDE プラグインの nightly 相当のチェック・E2E・配る zip・文言の日英・Android Studio・画面の網羅率

- 10-1: `run-ide-plugin-nightly.py` で `ide-plugin-nightly.yml` の `pbt` ジョブ（uiTest の property-based tests を
  20倍の系列数で）を手元で走らせる。オーケストレータが自分で走らせてよい。1つでも落ちたら priority 10 の警告。
  結果は `ide-plugin-nightly.md`、ログは `tmp/ide-plugin-nightly/`。
- 10-2: `run-ide-plugin-e2e.py` で `integrationTest`（channel D の Driver smoke。実 IDE を起動して sample/jvm の写しへ
  ツールウィンドウから生成する）を手元で走らせる。ci.yml にも ide-plugin-nightly.yml にも無く「手で回す」とされた
  まま忘れられがちなので、ここで必ず一度は通す。実 IDE のウィンドウを開くので、ディスプレイのあるセッションが要る。
  オーケストレータが自分で走らせてよい。落ちたら priority 10 の警告。smoke は 1 本ごとに IDE の写しを約 8GB 残すので、
  スクリプトは 1 クラスずつ流して写しを消す（まとめて流すとディスクが尽きる）。結果は `ide-plugin-e2e.md`、ログは
  `tmp/ide-plugin-e2e/`。
- 10-3: 配る zip を確かめる。IDE プラグインは Marketplace に出さず、Release に添付する `katachi-intellij-plugin-<IDE の版>.zip` で配る
  （実験的。プラグインの版は katachi と別で、catalog の `katachiIntellij`）。説明文と change-notes の版は直書きなので、版を上げるたびに古いまま残りやすい。
  `check-ide-plugin-zip.py` が zip を組まずにソースで確かめる（zip の名前と publish.yml、`plugin.xml` の description・change-notes の版、
  since-build・until-build、プラグインのコードが変わったのに `katachiIntellij` が基準と同じ、など）。**判断のいらない script の手順**で、クラウドでも回り、
  食い違いは priority 8 の警告として `ide-plugin-zip.md` に書かれる。zip の組み立て（`buildPlugin`・`verifyPluginStructure`）は CI が見る。
- 10-4: 文言の日英。`list-ide-plugin-texts.py --base <基準>` で、bundle を通っていない英語・日本語の直書き、訳し忘れの鍵
  （bundle とツールウィンドウ）、plugin.xml の直書きを候補として出し（`tmp/ide-plugin-texts.md`）、subagent（sonnet）に画面に出る直し忘れか意図した英語かを
  判定させる（直させない）。鍵の突き合わせは 8 のテストが見るが、直書きはテストで拾えない。直し忘れは priority 5 か 3
  （ja にしか無い鍵は 9）。基準から文言の置き場が変わっていれば、日本語の IDE での目視を `TODO.html` に載せる。
  結果は `ide-plugin-texts.md`。
- 10-5: `run-ide-plugin-e2e.py --android-studio` で 10-2 と同じ smoke を `integrationTestAndroidStudio`（本物の Android Studio
  で起動する）で走らせる。katachi は Android Studio の利用者にも配る。Android Studio は Gradle sync などが IDEA と違い、
  IDEA で通っても Android Studio で動くとは限らない（KATACHI-363）。nightly にも同じ smoke の job が
  あるが、落ちても気づきにくいので、ここで必ず一度は通す。10-2 と同じくディスプレイのあるセッションが要り、
  オーケストレータが自分で走らせてよい。落ちたら priority 10 の警告。結果は
  `ide-plugin-android-studio.md`、ログは `tmp/ide-plugin-android-studio/`。
- 10-6: 画面の網羅率。IDE プラグインの画面を「preview（`renderPreview` の PNG）」か「smoke（`integrationTest` のスクリーンショット）」の
  どちらかで絵として見ているかを、`katachi-intellij-plugin/SCREENS.md`（画面ごとの行）と実物で突き合わせる。画面を足しても絵を足し忘れた
  ことはどこにも出ず、ツールウィンドウと生成ダイアログのほかは、絵が 1 枚も無い画面が残りやすい。`check-ide-screens.py` が
  表と実物の食い違い（A）と網羅率・基準から変わった行（B）を出し（`tmp/ide-screens-material.md`）、オーケストレータが自分で走らせてよい。
  結果は `ide-plugin-screens.md`。
- 10-7: ドキュメントに載せる IDE プラグインの画像を撮り直す。`katachi-intellij-plugin/screenshots/`（一覧は同じ場所の README.md）に載せる画像を残しておき、
  `collect-ide-screenshots.py --collect` が、10-2 の smoke と `renderPreview` が build に出した元の絵をそこへ置いて、その版の見た目に差し替える。
  10-2 のあと（smoke の画像が要る）に、オーケストレータが自分で走らせてよい。置いた画像は、タグより前にマージする修正 PR に入れる。
  食い違い（A）は priority 5、撮り直せなかった画像は件数だけ書く。結果は `ide-plugin-screenshots.md`。

詳細: [references/ide-plugin-nightly.md](references/ide-plugin-nightly.md)

## 9. インストールキットのチェック

- 9-1: `build-katachi-cli.sh` で katachi コマンド（brew で配るのと同じ形の `bin/katachi`）を組み、先に `check-install-kit-smoke.sh`
  （fixture の Gradle は起動しない。2〜5 分）でサブコマンドの振る舞いを確かめ、次に `check-install-kit.sh` で
  合成の Gradle プロジェクト（fixture。16 種）に作業用ディレクトリ（skill のテンプレート）→ `katachi scaffold` → `./gradlew <module>:test` を通し、
  「Unexpected だけで落ちる」（配線は正しい）かを確かめる。
  オーケストレータが自分で走らせてよい。1つでも NG なら priority 10 の警告。結果は `install-kit.md`、fixture とログは `tmp/install-kit/`。
- 9-2: 統合テスト。subagent（opus）が AI エージェントとして手順書（ja / en）どおりに実在のプロジェクトの写しへ最後まで導入し、
  もう1体が手順書・katachi コマンド・チェックリストの食い違いを読んで確かめる。katachi コマンドは 9-1 で組んだ今回の版を使う。**手順書が適切か**を見る。結果は `install-e2e.md`。
  6-1 の配信を配信元に使うので、9-2 が終わるまで配信を止めない。
- 9-3: 各社のいちばん小さいモデル（claude haiku・小さい codex・小さい Gemini）に katachi skill を使わせ、決まった課題（導入・Role 追加・制約の追加）を
  決まった採点で測る。`skill-eval.py` が作業場所を作り・採点し・前回の数字（`skill-eval-baseline.json`）と並べる。判定するのは点と読んだ skill の量（入力トークンは並べて見るだけ）。
  **測るだけ**で、落ちた行が 2 本続いたときに初めて skill の磨き込みに入る（点: priority 8、読む量だけ: priority 6）。
  9-2 は強いモデルで手順書の適切さを読むので、小さいモデルが途中で止まること・読ませる量が増えたことは映らない。結果は `skill-eval.md`。

詳細: [references/install-kit.md](references/install-kit.md)・[references/skill-eval.md](references/skill-eval.md)（9-3）

## 11. ドキュメントがガイドのルールに沿っているか

日本語の全ページ・README.ja.md・katachi skill（`skills/katachi/`）のコード例と本文が、ガイドに書かれたルール・ベストプラクティスに
沿っているかを確かめる（直さず報告する）。ルールの出どころは既定で `docs/src/content/docs/ja/guides/` の basic-api・role・
layout。**チェックの前に**、ほかのガイド（generate-code-from-template・processor・baseline など）と
`docs/AGENTS.md` にもルールがあるかを確かめ、あれば対象に足して、何をどこから拾ったかを結果に書く。
1体目がチェックリストを作り、ページのまとまりごとの subagent が並列に照合する。結果は `docs-rules.md`、中間物は `tmp/docs-rules/`。
詳細: [references/docs-rules.md](references/docs-rules.md)

## 12. benchmark の棚卸し

`check-benchmark.py` で材料（`tmp/benchmark-material.md`）を出し、3 つを見る。オーケストレータが自分で走らせてよい。結果は `benchmark.md`。

- 範囲: `benchmark/README.md` の対応表の行ごとに、基準から変わったコンポーネントのベンチが今も足りているか。未確認の行と、
  足すか測らないかを決めきれない行は priority 5 で聞く。決まったら対応表の「確認した版」を今回の版に上げる
- 数値: gh-pages の履歴から、基準の版 → 今 の倍率。time 1.5 倍・alloc 1.2 倍以上は priority 8 の警告
- 鮮度: 履歴が main の先頭まで続いているか（止まっていれば priority 8）、固定しているコミット・版、週 1 の gradle-profiler

benchmark は `check` に入らず、8 も bench ジョブを飛ばすので、ここで見ないとリリースまで誰も見ない。
詳細: [references/benchmark.md](references/benchmark.md)

## 13. 探索的検証

1〜12 は決めた物差しを全件に当てる検査型。13 は**利用者の目線で、手順書にない触り方をして問題を探す**（KATACHI-402）。
コンポーネントごとのチャーター（[references/exploratory/](references/exploratory/)。誰として・何を・どれくらいだけで、手順は書かない）を
subagent に渡し、9-1 で組んだ配布物だけを入口に 45〜60 分ずつ並列に触らせる。結果は `exploratory-<コンポーネント>.md`（発見は再現手順が書けるものだけ。
`decisions.py match --drop` で過去の判断と同じものを外す）。p7 以上は TODO.html に載せ、直す PR で再現を検査（fixture・spec）に昇格させる。
IDE plugin は Mac で人が 15 分触る（AI が環境と観点カードを用意）。`exploratory.py list` でチャーターの書式を検査する。
Mac で Codex が動くときは、領域を限定しない広域の遊撃を 1 セッション足す（Claude の「触れなかったところ」を渡して被りを避け、発見は別の Claude が再現して確認済みだけ採用。動かなければ飛ばして Claude だけで進める。KATACHI-407）。
週替わりの nightly 版は [references/exploratory-nightly.md](references/exploratory-nightly.md)。
詳細: [references/exploratory.md](references/exploratory.md)

## 14. katachi skill の版チェック

利用者は `gh skill install TBSten/katachi katachi` で skill を入れ、これは**最新のタグ付き Release の `skills/katachi/`** を入れる。つまり skill は
タグを打った時点の中身が届き、タグのあとの直しは次のリリースまで届かない。タグの前に、skill がこのリリースの版に合っているかを確かめる（直さず報告し、
`skills/katachi/` 宛ては聞かずに直す）。

`check-skill-version.py` で材料（`tmp/skill-version-material.md`）を出し、3 つを見る。オーケストレータが自分で走らせてよい。結果は `skill-version.md`。

- 古いもの: skill の import・名前が今の公開 API に在るか、基準から消えた・動いた宣言が残っていないか、違反の種類・「experimental」の行・版と要件の直書きが今の実装と合うか
- 新しいもの: 増えた API・CLI のサブコマンド・オプション・違反の種類のうち、skill の手順が頼るものが入っているか（API は docs に任せる立てなので、大半は要らない）
- タイミング: 未コミットの skill の変更（タグに入らない）、skill が張る docs の URL が在るか（最新の凍結版に無いページは deploy まで 404）、開発版を指していないか

5 は docs しか走査せず、`KatachiSkillSpec` は `katachi <コマンド>`・相対リンク・チェックリストの項目 id だけを見る。14 は、その 2 つと 9-2 が通っても残るずれを見る。
詳細: [references/skill-version.md](references/skill-version.md)

## 15. サンプルの点検

`sample/`（jvm・android・kmp・custom-processor）は利用者が写す見本で、CI（`checkSample*`）は「今の定義で緑になる」ことしか見ない。
**新しい版で使えるようになった機能をサンプルが見せているか**と、**見本として機能しているか**（非推奨の書き方・嘘になったコメント・切れたリンク・配線）を、
タグの前に 1 回確かめる（直さず報告し、足す・直すものは修正 PR にまとめてタグより前にマージする）。

`check-sample-coverage.py` で材料（`tmp/sample-coverage-material.md`）を出し、2 つを見る。オーケストレータが自分で走らせてよい。結果は `sample-coverage.md`。

- 新しいもの: 基準から増えた公開宣言・CLI・Gradle プラグインの公開メンバがサンプルのどこに出るか（どれにも出ないものが、足す候補）。公開 DSL の全体で「見せていない機能」「1 つのサンプルだけが見せている機能」も見る
- 見本として: 非推奨の API を使っていないか、コメント・README の「まだ」「予定」が今の実装と合うか、README の相対リンクと棚上げの件数、`sample/` の各ディレクトリが build と CI に登録されているか

8 は「動くか」、5 は「古い書き方・コメントの嘘」、15 は「増えた機能が出るか」を見る。
詳細: [references/sample-coverage.md](references/sample-coverage.md)

## 16. 影響コンポーネントごとの検証の網羅

8・10-6・12・13・15 は、テスト・画面の絵・ベンチ・探索・サンプルを、手段ごとの物差しで別々に見る。**コンポーネントを横に並べて、
今回何が変わったか・それを確かめるものが揃っているか**を見る場所が無かったので、ここで一律に見る（KATACHI-580）。8・10-6・12・13・15 は
この手順の手段別の詳細にあたり、結果は 16 の一覧から辿る。

`check-component-coverage.py` で材料（`tmp/component-coverage-material.md`）を出し、3 つを見る。Gradle を使わず数秒で終わるので、どの手順とも重ねてよい。
オーケストレータが自分で走らせ、行の見直しも自分でする。結果は `component-coverage.md`。

- 表と実物: [`component-coverage.md`](component-coverage.md)（コンポーネントごとのテスト・サンプル・見本・探索）が、`impact-components.json` の全コンポーネント・実在のパス・チャーターと合っているか
- 揃っているか: 基準から変わったコンポーネントごとに、本体の変更に対してテストが変わったか・公開宣言が増えたのにサンプルが変わったか・見本・探索が薄くないか
- 穴: 変わったかに関わらず、表に `未整備` と書かれているもの（毎回並べる。決めるのは人）

`なし: 理由` の欄は、公開宣言が増えたコンポーネントについて、理由が今も正しいかを読み直す。行を見直したら「確認した版」を今回の版に上げる。
詳細: [references/component-coverage.md](references/component-coverage.md)

## 7. 報告

- **`TODO.html` は 7 を待たずに作り、状況が変わるたびに更新する**（subagent が返るたび・利用者が答えるたび）。
  利用者の手が要るもの（直すか決める / 判断 / 目を通す / 操作）だけを並べる。`index.html`（結果をひとまとめにしたもの）は `workflow.py report` が
  状態とチェックリストから作る。どちらも `.local/release-v<版>/` の直下。詳細: [references/report-html.md](references/report-html.md)
- 報告は `workflow.py report --summary "<リリースノートの要約>"` が、下の形で出す。全手順が終わっていること（done・failed・skipped のどれか）、チェックリストに `{TODO}` が
  残っていないこと、`TODO.html` があること、`decisions.py check` が通ること、要約が 1〜5 文・各 100 字以内であることを確かめ、足りなければ何が足りないかを出して止まる。
  重要な警告の集計（落ちた script と、成果物の `[WARN / priority 7 以上]`）も script がやる。AI が決めるのは要約の文だけ
- 10-6（IDE の画面の網羅率）の指摘のうち priority 5（表と実物の食い違いが残る・基準から変わった画面に絵が無い）は、重要な警告には載せず、
  軽微な警告の内訳に件数で書く。未撮影の行の一覧は `ide-plugin-screens.md` にあり、TODO.html には載せない（撮る・撮らないは `SCREENS.md` に残る）。
- 8・10-1・10-2・10-5・9-1（CI と同等のチェック・IDE プラグインの nightly 相当・IDE プラグインの E2E・Android Studio での E2E・インストールキット）
  が1つでも落ちていれば、それは priority 10 の警告として「⚠️ 重要な警告」に必ず載せる。
- 13（探索的検証）の発見のうち priority 7 以上は、「⚠️ 重要な警告」に載せる（TODO.html の「1. リリース前に直すか決める」と同じ内容）。
- 14（skill の版チェック）の指摘のうち priority 7 以上（古い API・違反の種類の食い違い、未コミットの skill の変更、開発版を指す行）は、「⚠️ 重要な警告」に載せる。skill の直しは、タグを打つ前にマージされていること。
- 15（サンプルの点検）の指摘のうち priority 7 以上（サンプルが非推奨の API を見本に書いている、`sample/` が CI に登録されていない、など）は、「⚠️ 重要な警告」に載せる。サンプルの直しは、タグを打つ前にマージされていること。
- 16（影響コンポーネントごとの検証の網羅）の指摘のうち、表と実物の食い違いは priority 5、「要確認」の行（本体を変えたのにテストが変わっていない・公開宣言が増えたのにサンプルが変わっていない）は priority 6。
  重要な警告には載せず、軽微な警告の内訳に件数で書く。`未整備` の一覧は TODO.html の「2. 判断してほしい」に、埋めるか・要らないと決めるかを聞く形で載せる（決まったら表を `なし: 理由` か実在のパスに直す）。
- 上記のステップを実行してきた中で見つけた警告をサマライズし重要なものがあればユーザに警告する。
  過去の判断と同じもの（decisions/）は警告に数えない。
- 報告の前に、この回で利用者が答えた判断が decisions/ に書き足されているかを確かめる（`decisions.py check` が通ること）。
- 形式は以下（`report` の出力。外れないように厳密に処理する）。
  ```
  ✅ リリース前チェック完了

  - 結果: file://{index.html の絶対パス}
  - TODO: file://{TODO.html の絶対パス}（{n} 件）
  - チェックリスト: file://{prerelease-check-list.md の絶対パス}
  - リリースノート: file://{.local/release-v0.0.0/release-note.md の絶対パス}
  
  ---
  
  ## リリースノート概要
  
  {file://{.local/release-v0.0.0/release-note.md をサマライズして 100 文字/文, 標準3文(最大でも5文) 以内にした内容}

  ---

  ## ⚠️ 重要な警告 {重要な警告がない場合はセクションごとトルツメ}

  ### {警告内容タイトル}

  {詳細}

  ---

  ## 軽微な警告

  - xx 件
  - 過去の判断どおりで出さなかったもの: xx 件（decisions/）
  - 詳細: file://{prerelease-check-list.md の絶対パス}

  ---
  ```

    - 重要な警告がある場合は `✅ リリース前チェック完了` -> `⚠️ リリース前チェック完了` にする。
    - 重要な警告の詳細はダラダラ書きすぎない。

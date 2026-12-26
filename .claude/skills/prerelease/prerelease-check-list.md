# リリース前チェックリスト

## 1. 前提チェック

- [ ] 今回のリリースバージョン: {TODO}
- [ ] publish 済の直前のリリースバージョン: {TODO}
- [ ] 過去の判断（decisions/）: {TODO} 件 / 問題 {TODO} 件 / 見直す条件 {TODO} 件

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 2. 日本語 -> 英語へのドキュメント更新

- [ ] translate-ja-en を実行した: {TODO}
- [ ] 訳し直しが要る組が残っていない（`list-targets.py` の結果）: {TODO}

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 3. 公開範囲（可視性）のチェック

- [ ] public（注釈なし）: {TODO 件数} 件 / 要検討 {TODO} 件
- [ ] public + `@InternalKatachiApi`: {TODO 件数} 件 / 要検討 {TODO} 件
- [ ] public + `@ExperimentalKatachiApi`: {TODO 件数} 件 / 要検討 {TODO} 件
- [ ] 一覧: {TODO file://.local/release-v0.0.0/visibility-check.md の絶対パス}
- [ ] 過去の判断どおりで要検討にしなかった: {TODO} 件 / 見直し候補 {TODO} 件（decisions/api.md）

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 4. リリースノート

- [ ] リリースノート: {TODO file://.local/release-v0.0.0/release-note.md の絶対パス}
- [ ] BREAKING CHANGE: {TODO} 件
- [ ] 未コミットの変更がリリースに入らないことを確かめた: {TODO}

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 5. 実装・挙動とドキュメントの不整合

- [ ] check-docs-against-impl の結果: {TODO file://.local/release-v0.0.0/docs-vs-impl.md の絶対パス}
- [ ] 食い違い: {TODO} 件（priority 7 以上: {TODO} 件）
- [ ] 過去の判断どおりで出さなかった: {TODO} 件 / 見直し候補 {TODO} 件（decisions/docs.md）

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 6. ドキュメントサイトと API リファレンスの巡回

- [ ] `generateApiDocs` と `pnpm run build` が通った: {TODO}
- [ ] en: {TODO} ページ / 問題 {TODO} 件
- [ ] ja: {TODO} ページ / 問題 {TODO} 件
- [ ] api-docs: {TODO} ページ / 問題 {TODO} 件
- [ ] 巡回の結果: {TODO file://.local/release-v0.0.0/site-crawl.md の絶対パス}
- [ ] スクリーンショット: {TODO file://.local/release-v0.0.0/screenshots/ の絶対パス}
- [ ] 過去の判断どおりで出さなかった: {TODO} 件 / 見直し候補 {TODO} 件（decisions/docs.md）

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 8. CI と同等のチェック

- [ ] 通った: {TODO} / {TODO}（`run-ci-checks.py`）
- [ ] 結果: {TODO file://.local/release-v0.0.0/ci-checks.md の絶対パス}

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 9. インストールキットのチェック

- [ ] 9-1 スモーク: pass {TODO} / fail {TODO}（`check-install-kit-smoke.sh`）
- [ ] 9-1 通った: {TODO} / {TODO}（`check-install-kit.sh`）
- [ ] 9-1 結果: {TODO file://.local/release-v0.0.0/install-kit.md の絶対パス}
- [ ] 9-2 手順書どおりに最後まで導入できた: ja {TODO} / en {TODO}
- [ ] 9-2 所見: {TODO} 件（priority 7 以上: {TODO} 件）
- [ ] 9-2 結果: {TODO file://.local/release-v0.0.0/install-e2e.md の絶対パス}
- [ ] 9-3 弱いモデルで skill を測った: {TODO} 本（測っていない道具: {TODO}）
- [ ] 9-3 前回より落ちた行: {TODO} 件（もう 1 本測って「ぶれ」だった行: {TODO} 件）
- [ ] 9-3 結果: {TODO file://.local/release-v0.0.0/skill-eval.md の絶対パス}
- [ ] 過去の判断どおりで出さなかった: {TODO} 件 / 見直し候補 {TODO} 件（decisions/install.md・environment.md）

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 10. IDE プラグインの nightly 相当のチェック・E2E・配る zip・文言の日英・Android Studio・画面の網羅率

- [ ] 10-1 通った: {TODO}（`run-ide-plugin-nightly.py`）
- [ ] 10-1 seed / scale: {TODO}
- [ ] 10-1 結果: {TODO file://.local/release-v0.0.0/ide-plugin-nightly.md の絶対パス}
- [ ] 10-2 通った: {TODO}（`run-ide-plugin-e2e.py`）
- [ ] 10-2 結果: {TODO file://.local/release-v0.0.0/ide-plugin-e2e.md の絶対パス}
- [ ] 10-3 zip の名前と plugin.xml の版・説明文・change-notes が今回の版: {TODO}
- [ ] 10-3 結果: {TODO file://.local/release-v0.0.0/ide-plugin-zip.md の絶対パス}
- [ ] 10-4 直し忘れ: 直書き {TODO} 件 / 訳し忘れの鍵 {TODO} 件 / ツールウィンドウ {TODO} 件 / ja だけの鍵 {TODO} 件 / plugin.xml {TODO} 件
- [ ] 10-4 日本語の IDE での目視: {TODO 要る（TODO.html に載せた） / 要らない（基準から文言の置き場が変わっていない）}
- [ ] 10-4 結果: {TODO file://.local/release-v0.0.0/ide-plugin-texts.md の絶対パス}
- [ ] 10-5 通った: {TODO}（`run-ide-plugin-e2e.py --android-studio`、Android Studio の版: {TODO}）
- [ ] 10-5 結果: {TODO file://.local/release-v0.0.0/ide-plugin-android-studio.md の絶対パス}
- [ ] 10-6 画面の網羅率: 行 {TODO} 件 / 絵がある {TODO} 件（preview {TODO}・smoke だけ {TODO}）/ 未撮影 {TODO} 件 / 撮らない {TODO} 件
- [ ] 10-6 表と実物の食い違い（A）: {TODO} 件（直した {TODO} 件）/ 基準から変わったのに絵が無い行: {TODO} 件 / 確認した版を今回の版に上げた行: {TODO} 件
- [ ] 10-6 結果: {TODO file://.local/release-v0.0.0/ide-plugin-screens.md の絶対パス}
- [ ] 10-7 ドキュメント用の画像: 表 {TODO} 枚 / 撮り直した {TODO} 枚 / build に元の絵が無くて飛ばした {TODO} 枚 / 表とディレクトリの食い違い（A）: {TODO} 件
- [ ] 10-7 結果: {TODO file://.local/release-v0.0.0/ide-plugin-screenshots.md の絶対パス}
- [ ] 過去の判断どおりで出さなかった: {TODO} 件 / 見直し候補 {TODO} 件（decisions/ide-plugin.md・environment.md）

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 11. ドキュメントのルール適合

- [ ] ルールの出どころに足したページ: {TODO ページ名（既定の4ページ以外）}
- [ ] 違反: {TODO} 件（priority 7 以上: {TODO} 件）
- [ ] 結果: {TODO file://.local/release-v0.0.0/docs-rules.md の絶対パス}
- [ ] 過去の判断どおりで出さなかった: {TODO} 件 / 見直し候補 {TODO} 件（decisions/docs.md、Review に登録する前の `decisions.py match --drop` を含む）
- [ ] Review に登録: {TODO} 件（ユーザ影響あり {TODO} 件 / なし {TODO} 件）。`review check` の問題・注意（impact・recommend の書き漏れ）0 件

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 12. benchmark の棚卸し

- [ ] 範囲: 対応表の見直した行 {TODO} 行（確認した版を上げただけ {TODO} / 聞いた {TODO}）。対応表と実物の食い違い {TODO} 件
- [ ] 数値: 警告 {TODO} 件 / 注意 {TODO} 件（{TODO 基準} → HEAD、{TODO} 系列）
- [ ] 鮮度: 履歴の最後 {TODO sha と日付} / 固定しているコミット・版の見直し {TODO} 件 / 週 1 の gradle-profiler {TODO 日付と結果}
- [ ] 結果: {TODO file://.local/release-v0.0.0/benchmark.md の絶対パス}
- [ ] 過去の判断どおりで出さなかった: {TODO} 件 / 見直し候補 {TODO} 件（decisions/benchmark.md）

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 13. 探索的検証

- [ ] 回したチャーター: {TODO core / konsist-konture / file-content / gradle-plugin / cli-script / diff / docs / ide-plugin（人）}（`exploratory.py list` の書式の検査 {TODO} 件）
- [ ] 発見: p7 以上 {TODO} 件 / p6 以下 {TODO} 件 / 再現手順が書けず捨てた {TODO} 件
- [ ] 検査に昇格できた（直す PR で fixture・spec に足した）: {TODO} 件
- [ ] かかった時間: {TODO チャーターごと}
- [ ] IDE plugin（人が触る回）: {TODO 観点カードを TODO.html に載せた / 回さない（理由）}
- [ ] Codex の広域の遊撃（Mac）: {TODO 回した（Codex だけが見つけた確認済み n 件・再現できなかった n 件・利用枠の上限に達したか）/ 飛ばした（理由: 動かなかった・利用枠）}
- [ ] 結果: {TODO file://.local/release-v0.0.0/exploratory-<コンポーネント>.md の絶対パス（チャーターごと）}
- [ ] 過去の判断どおりで出さなかった: {TODO} 件 / 見直し候補 {TODO} 件（decisions/ の `file: exploratory:…`）

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 14. katachi skill の版チェック

- [ ] 古いもの: import {TODO} 件 / 消えた・動いた宣言 {TODO} 件 / 違反の種類 {TODO} 件 / experimental の行 {TODO} 件 / 版・要件の直書き {TODO} 件
- [ ] 新しいもの: skill に足すと決めたもの {TODO} 件（API・CLI・違反の種類）
- [ ] タイミング: 基準からの skill のコミット {TODO} 件 / 未コミットの変更 {TODO} 件 / 404 の URL {TODO} 件 / deploy まで 404 のページ {TODO} 件 / 開発版を指す行 {TODO} 件
- [ ] 指摘: {TODO} 件（priority 7 以上: {TODO} 件）。直す PR をタグの前にマージした: {TODO}
- [ ] 結果: {TODO file://.local/release-v0.0.0/skill-version.md の絶対パス}
- [ ] 過去の判断どおりで出さなかった: {TODO} 件 / 見直し候補 {TODO} 件（decisions/install.md・process.md）

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 15. サンプルの点検

- [ ] 新しい機能: 増えた公開宣言 {TODO} 件のうちどのサンプルにも出ない {TODO} 件 / サンプルに足すと決めたもの {TODO} 件 / 見せないと決めたもの {TODO} 件
- [ ] 見本として: 非推奨の使用 {TODO} 件 / 古いコメント・README {TODO} 件 / 切れたリンク {TODO} 件 / 配線の漏れ {TODO} 件 / サンプル同士の食い違い {TODO} 件
- [ ] 指摘: {TODO} 件（priority 7 以上: {TODO} 件）。直す PR をタグの前にマージした: {TODO}
- [ ] 結果: {TODO file://.local/release-v0.0.0/sample-coverage.md の絶対パス}
- [ ] 過去の判断どおりで出さなかった: {TODO} 件 / 見直し候補 {TODO} 件（decisions/process.md）

<details>
    <summary>memo</summary>

    {TODO}

</details>

## 16. 影響コンポーネントごとの検証の網羅

- [ ] 行: {TODO} 件 / 基準から変わった行 {TODO} 件 / 要確認 {TODO} 件（本体を変えたのにテストが変わっていない {TODO}・公開宣言が増えたのにサンプルが変わっていない {TODO}・行が未確認 {TODO}）
- [ ] 残っている穴（`未整備`）: {TODO} 件（前の回から増えた {TODO} 件・埋めた {TODO} 件）
- [ ] 表と実物の食い違い（A）: {TODO} 件（直した {TODO} 件）/ 場所に入らない変更 {TODO} ファイル / 確認した版を今回の版に上げた行: {TODO} 件
- [ ] 結果: {TODO file://.local/release-v0.0.0/component-coverage.md の絶対パス}
- [ ] 過去の判断どおりで出さなかった: {TODO} 件 / 見直し候補 {TODO} 件（decisions/process.md）

<details>
    <summary>memo</summary>

    {TODO}

</details>

## この回で書き足した判断

- [ ] 利用者が答えた判断を decisions/ に書き足した: {TODO} 件（`decisions.py check` が通る）

## そのほか

<details>
    <summary>memo</summary>

    {TODO}

</details>

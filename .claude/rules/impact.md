# 影響範囲の書き方

PR 本文・Notion チケット・調査レポート・チャットの報告で変更の影響範囲を書くときは、[`CONTRIBUTING.ja.md`](../../CONTRIBUTING.ja.md) の「影響範囲を書く」の形に従う。

- 3 段: メインの変更 / 軽微な変更 / テスト・動作確認 › コンポーネント › `new` / `update` / `fix` / `delete`: 箇所 … 内容
- 利用者の書き換えが要る変更は `update!` のように `!` を付け、Before / After を必ず書く
- コンポーネント名は CONTRIBUTING の一覧から選ぶ。core の中の部品（layout・role・検査・processor API・katachiDiff など）は、一覧のいちばん内側の名前を `layout › …`・`katachiDiff › …` のように箇所の頭に書く
- ファイル・Role の一覧は katachiDiff のコメントに任せて書かない
- PR は [pull-request.md](pull-request.md) のとおり `.github/scripts/pr.py` で出す。本文は `.github/pull_request_template.md` と同じ枠に script が組み立てる
- `影響:<コンポーネント>` ラベルは、「メインの変更」のコンポーネントごとに script が付ける（core は `影響:core/DSL`、IDE plugin は `影響:IDE plugin/MCP` のように 2 段目まで。IDE plugin のエディタの中だけ `影響:IDE plugin/エディタ/ガター` のように 3 段目まで。CLI と script は `影響:CLI・script`）。`規模:〜` は workflow が付ける。詳しくは CONTRIBUTING の「PR のラベル」、コンポーネントの名前・色・説明の正は直下の `impact-components.json`（足すときはここだけを直し、`python3 .github/scripts/pr.py generate` で `.github/labels.json`・schema・バッジを作る）

## PR に書くときの例

`.github/pull_request_template.md` の「## 影響範囲」をこう埋める（チケット・関連 PR の後ろ、詳しい説明の前）。「テスト・動作確認」だけは `##` で `## 影響範囲` と並べる。関連 PR が無い PR は `## 関連 PR` の節ごと消す。

```md
## 影響範囲

### メインの変更

- CLI
  - new: `katachi <file>.katachi.kts` … スクリプトを実行する
- konsist
  - update!: ktFileContent … enum の項目が deny by default に
    - Before: ``allow(enum, `class`, "Color")``
    - After: ``allow(enum, `class`, "Color") { allow(entry, "*") }``

### 軽微な変更

- core
  - fix: katachiDiff › ignore() の場所 … no role と数えない

## テスト・動作確認

- script: `KatachiScriptSpec` 13 件（CI）
- IDE plugin: プラットフォームのテストは CI で初めて走る（手元では未確認）
```

- コンポーネントの中で箇所が続くときは、種類ごとに 1 行ずつ書く（`new` を 2 行並べてよい）
- 中身が無いグループは「- なし」と書いて見出しを残す

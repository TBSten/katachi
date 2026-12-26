# PR の出し方

PR は [`.github/scripts/pr.py`](../../.github/scripts/pr.py) で出す。コミット・push・PR の作成（あれば更新）・本文の送り直し・影響ラベル・assignee・レビュー依頼までを 1 回で行う。手で `gh` や GitHub のツールを呼んで作らない（本文の形・ラベル・送り直しが抜けるため）。

1. 差分を読んで決めることだけを JSON に書く。置き場は `.local/pr/<ブランチ名の末尾>.json`（コミットしない）。ひな形は `python3 .github/scripts/pr.py skeleton`、形は [`.github/scripts/pr.schema.json`](../../.github/scripts/pr.schema.json)
2. `python3 .github/scripts/pr.py check <json>` で本文を見る（何も書き換えない）
3. `python3 .github/scripts/pr.py open <json>` で出す。コミットしていない変更があれば、JSON の `commit.message` で全部 1 つのコミットにする
4. 出力の最後の「このあとやること」を上から順にやる（Notion のチケットの更新・PR の購読・CI の見届け）。「直すこと」が出たら、それも直す

- 直したあと・影響範囲を書き直したあとは、JSON を直して同じ `open` をもう一度実行する（PR は増えず、タイトル・本文・影響ラベルがそろう）
- 影響範囲（`impact`）の書き方は [impact.md](impact.md)。JSON の `component` は CONTRIBUTING の一覧の名前（core は `core/DSL`、IDE plugin は `IDE plugin/MCP` のように 2 段目まで。IDE plugin のエディタの中だけ `IDE plugin/エディタ/ガター` のように 3 段目まで）で、バッジの色と `影響:〜` ラベルは script が直下の `impact-components.json`（台帳）から決める
- 依頼者の行・生成元の行のように、セッションごとに決まる本文の先頭と末尾は `header`・`footer` に入れる
- 「ユーザ目線での変化」（`userFacingChanges`）は、文章を並べずに `beforeAfter` で今までとこれからを対にする（script が横並びの表にする）
- 影響範囲が複雑な PR（メインの変更が 3 行以上・2 コンポーネント以上・breaking あり のどれか）は、`userFacingChanges.diagram` に変化を表す mermaid の図を入れる。入れないと script が止まる（画像を貼ったなどで要らないときは `noDiagramReason`）。単純な PR には無理に入れない
- スクショ・画像は `details` の Markdown に書く
- 自由に書く欄には長さの上限があり、超えると script が止まる。数は schema の `x-limits`、どの欄がどれに従うかは `x-limit`（全角 1 文字を 1、半角を 0.5 と数える）
  - 表のセル: 短く保つ列（箇所など）は 50 文字 × 2 行、少し詳しく書ける列（変更内容・今まで / これから）は 50 文字 × 3 行
  - 箇条書き: 1 項目 100 文字・3 階層まで。「テスト・動作確認」は見える行が 12 行、「詳細」は 30 行まで
  - 収まらない分は削るか、`details` の `<details><summary>…</summary> … </details>`（折りたたみ）に移す。折りたたみの中は行数に数えない
- 箇条書きを `- **見出し**。説明` と書かない。見出しを親の項目にし、説明を子の項目に分ける
- script を直したら `python3 -m unittest discover -s .github/scripts -p 'test_*.py'`

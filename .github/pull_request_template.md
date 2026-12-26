<!--
書き方は CONTRIBUTING.ja.md の「影響範囲を書く」（English: "Writing the impact" in CONTRIBUTING.md）。
どのファイル・どの Role が変わったかは katachiDiff のコメントが自動で付くので、ここでは繰り返さない。
ラベル: 「メインの変更」のコンポーネントごとに 影響:<コンポーネント> を付ける（core は 影響:core/DSL、IDE plugin は 影響:IDE plugin/MCP のように 2 段目まで。IDE plugin のエディタの中だけ 影響:IDE plugin/エディタ/ガター のように 3 段目まで）。
規模:小/中/大 は workflow が付ける。詳しくは CONTRIBUTING.ja.md の「PR のラベル」。
-->

## チケット

<!--
KATACHI-nnn を Notion へのリンクで（例: [KATACHI-123](https://app.notion.com/p/…)）。タイトルにも主チケットの番号を入れる。
主チケットを先頭に書く。関係するチケット（調査・親・子）も全部、「関連」の折りたたみの中に書き、この PR で対応するものか、関係するだけかを添える。
-->

KATACHI-xxx

<details>

<summary>関連</summary>

- KATACHI-xxx
- KATACHI-xxx

</details>

## 関連 PR

<details>
<summary>関連 PR</summary>

<!--
この PR と関係する PR（前提・後続・同じ変更の分割など）を、関係性を添えて書く。
この PR が独立しており 関連 PR がないなら `## 関連 PR` ごとセクションをトルツメ。
-->

| PR                                                 | 関係性 |
|----------------------------------------------------|--------|
| [#xxx](https://github.com/TBSten/katachi/pull/xxx) |        |

```mermaid
flowchart LR
    prev["#xxx: 前提の PR"] --> this["この PR"] --> next["#xxx: 後続の PR"]
```

</details>

## 影響範囲

<!--
コンポーネントは視認性を上げるため、 img tag を利用した画像で表示する。画像は .github/badges/ のバッジ（core/DSL は core-dsl.svg のように、小文字にして記号を「-」に。日本語の入る名前は core-check.svg・core-ide.svg・ci-dev.svg）。
`python3 .github/scripts/pr.py open <json>` で出すと、この枠・バッジ・影響ラベルは script が埋める（.claude/rules/pull-request.md）。
コンポーネント名は CONTRIBUTING の一覧から選ぶ。core の中の部品は、いちばん内側の名前を箇所の頭に書く（例: `layout › …`・`katachiDiff › …`）。
バッジの色は直下の impact-components.json の色。台帳を変えたら `python3 .github/scripts/pr.py generate` でバッジ・labels.json・schema を作り直す。
種類は 種別の列に絵文字つきで書く: ➕ new / 🆙 update / 🐛 fix / 🗑️ delete。
利用者の書き換えが要るなら 種類のあとに ! を付け、絵文字のあとに ‼️ を足し（例: `🆙‼️ update!`・`🗑️‼️ delete!`）、すぐ下に Before / After を書く。
「メインの変更」は、いちばん重要と思う行の 箇所 の列だけ太字にする（例: **`.github/pull_request_template.md` › 関連 PR**）。
中身が無いグループは消さずに「なし」と書く。
-->

### メインの変更

| コンポーネント                                                                                      | 種別                                      | 箇所   | 変更内容 | 
|-----------------------------------------------------------------------------------------------------|-------------------------------------------|--------|----------|
| <img src="https://github.com/TBSten/katachi/raw/main/.github/badges/<バッジのファイル名>.svg" height="20" alt="コンポーネント名"> | <➕ new / 🆙 update / 🐛 fix / 🗑️ delete> | <箇所> | <内容>   |
| <img src="https://github.com/TBSten/katachi/raw/main/.github/badges/<バッジのファイル名>.svg" height="20" alt="コンポーネント名"> | <➕ new / 🆙 update / 🐛 fix / 🗑️ delete> | <箇所> | <内容>   |

<!-- or
なし
-->

### 軽微な変更

| コンポーネント                                                               | 種別                                      | 箇所   | 変更内容 | 
|------------------------------------------------------------------------------|-------------------------------------------|--------|----------|
| <img src="https://github.com/TBSten/katachi/raw/main/.github/badges/<バッジのファイル名>.svg" height="20" alt="コンポーネント名"> | <➕ new / 🆙 update / 🐛 fix / 🗑️ delete> | <箇所> | <内容>   |

<!-- or
なし
-->

## テスト・動作確認

<!-- 足したテストと、どこまで確かめたか。手元・CI・未確認を分けて書く（確かめていないことは「未確認」と書く） -->

-

## ユーザ目線での変化 詳細

<!--
ユーザからみて何が変わるのかがわかる解説を入れる。
今までとこれからを「| 今まで | これから |」の表で横に並べる。
影響範囲が複雑（メインの変更が 3 行以上・2 コンポーネント以上・`!` あり のどれか）なら、変化を表す図（mermaid）も入れる。
単に変更点を解説するだけではなく、必要に応じて png,svgを参照した図解、diff のような差分（緑と赤などで色付けして差分をわかりやすく）などが求められる。
-->

## 詳細

<!--
何をしたか・なぜか・気になる点。
箇条書きを基本にする（1 項目 100 文字・3 階層まで。「- **見出し**。説明」と書かず、見出しを親の項目に、説明を子の項目にする）。
経緯・補足・ログのように長くなるものは <details> に入れる。表のセルは 50 文字 × 2〜3 行まで（数の正は .github/scripts/pr.schema.json の x-limits）。
スクショや動画など見た目で分かるものがあれば貼る（Before / After、仕組みの図、GIF など。画像はリポジトリに残さない）。
新しい入口（DSL の語・検査の経路・processor・CLI のサブコマンド・Gradle のタスク）を足す・検査の通り道を作り変えるときは、
benchmark/README.md の対応表を見て、ベンチを足すか「測らない理由」を書く。
-->

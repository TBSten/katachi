# チャーター: json・yaml・xml・markdown

- 利用者像: Kotlin 以外のファイル（package.json、CI の yaml、AndroidManifest.xml、README）にも決まりがあり、katachi で検査したい人
- 場所: クラウド
- 目安: 45 分

## 観点

- 初めて書く: API リファレンスと KDoc の例だけで、手元のファイルの形を書き切れるか
- わざと間違える: allow-list を踏む（key・要素・属性・見出しを書き忘れる）、構文の壊れたファイルを置く
- 既定のまま: 何も書かない `jsonFileContent { }` で、報告が何を足せばよいかを示すか
- 環境違い: ネットワークが無いときの schema の URL、別 URL の `$ref` や JavaScript だけで通る `pattern` を持つ公開スキーマ

## 入口

- 使ってよい: mavenLocal に publish した `katachi-json`・`katachi-yaml`・`katachi-xml`・`katachi-markdown`（9-1 の `build-katachi-cli.sh` の publish）・API リファレンス（`api-docs/katachi-json` など）・公開されている JSON Schema（schemastore）
- 使わない: リポジトリ内の spec を流用すること（利用者は spec を持っていない）

## やってみること

- 実在のファイル（package.json・GitHub Actions の workflow・AndroidManifest.xml・README.md）を 1 つずつ選び、中身の制約を書いて通るまでにつまずく所
- 違反の報告の行番号とパス（`/scripts/build`・`/manifest/application/@android:name`）が、直す場所をそのまま指すか
- 同じ Role に名前の無い block を 2 つ書いたときの文面と、名前を付けたときの報告の見え方
- schemastore の schema を 5 つ以上渡し、止まるものと通るものを分ける。止まったときの文面で次の手が分かるか
- YAML のアンカー・複数ドキュメント、XML の名前空間・コメント・CDATA、Markdown の front matter 無し・入れ子の見出し
- 拡張子の違うファイル: `.yml` と `.yaml` が混ざる Role（`includeYml`・`ymlFileContent`）、`.babelrc`・`.svg`・`.mdx` のようにその形式の拡張子でないファイルだけの Role。「検査できなかった」の文面で次の手が分かるか
- `katachi lint` の直書きの指摘、katachiDocs の Role のページ、IDE 向けの定義 JSON の `backend`
- 日本語・英語の報告の文面

## 過去に見つかったもの

- なし（初回）。実装時に分かった制約は、Renovate・package.json・eslintrc の公開スキーマが読み込みで止まること（KATACHI-553）

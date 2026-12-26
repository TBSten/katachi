# 影響コンポーネントごとの検証の網羅

新しい機能・新しいコンポーネントを足す PR では、[`.claude/skills/prerelease/component-coverage.md`](../skills/prerelease/component-coverage.md) の表を見る。

- そのコンポーネントの行の 4 つの欄（テスト・サンプル・見本・探索）に、足りない手段が無いか確かめる。ある欄が `未整備` なら、足すか、要らない理由を `なし: 理由` に書く
- コンポーネントを増やしたら（`.github/labels.json` に `影響:〜` を足したら）、この表と [`benchmark/README.md`](../../benchmark/README.md) の対応表の両方に行を足す
- テスト・サンプル・パスを足した・名前を変えた・消したら、表のパスも合わせる
- 画面の絵は [ide-screens.md](ide-screens.md)、ベンチは [benchmark.md](benchmark.md) の表が正（この表には写さない）
- 「あとでテスト・サンプルを足す」をコードのコメントに残さない。表の `未整備` が、その記録

表と実物の食い違い（行が無い・実在しないパス・理由の無い `なし`）は `python3 .claude/skills/prerelease/scripts/check-component-coverage.py` が出す（CI には入れていない）。
基準から変わったコンポーネントに手段が揃っているかは、リリース前チェック（prerelease の手順 16）で見直す。

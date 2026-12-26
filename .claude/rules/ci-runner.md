# GitHub Actions のランナーの選び方

workflow の job を足す・直すときは、`runs-on` を job の中身で選ぶ。何でも `ubuntu-latest` にしない。

| job の中身 | `runs-on` |
|---|---|
| build しない軽い job（artifact を受け取ってコメント・ラベルを付ける、script を 1 本回す、Pages へ出す） | `ubuntu-slim` |
| Gradle・pnpm の build、テスト、ベンチ | `ubuntu-latest` |
| IDE プラグイン（絵の描画・実 IDE） | `macos-26`（理由は各 workflow のコメント） |
| OS ごとに確かめるもの（cli-smoke） | matrix で要る OS |

- `ubuntu-slim` は 1 vCPU・5 GB。job は 15 分で打ち切られる（`timeout-minutes` を 15 より大きくしても伸びない）
- `ubuntu-slim` は VM ではなく container で動く。特権の要る操作（Docker の中の Docker・mount）はできない。JDK は入っていない（Python・Node・git・gh・jq はある）
- `ubuntu-slim` の job に build の step を足すことになったら、`ubuntu-latest` に戻す
- ベンチの job は小さくしない。main の履歴と比べるので、同じ大きさのランナーで測り続ける
- ランナーの種類と制約は変わる。新しい種類を使う前に <https://docs.github.com/en/actions/reference/runners/github-hosted-runners> で確かめる

# CI が落ちたときの見方

CI（ci.yml・ide-plugin-check.yml・各 nightly）が落ちたら、**ログを開く前に**まず次を実行する。数千行のログ（PASSED の行がほとんど）を読まずに、落ちた理由だけが出る。

```sh
python3 .github/scripts/ci_failure_summary.py show --pr <PR の番号>      # PR の最新の run
python3 .github/scripts/ci_failure_summary.py show --branch main         # main の最新の run
python3 .github/scripts/ci_failure_summary.py show --run <run の id>
```

- 出るもの: 落ちた job と step、落ちたコマンドの `What went wrong`・Kotlin のコンパイルエラー、落ちたテストごとの message と stack の先頭
- 元は、各 job の最後の `Failure summary` step（`ci_failure_summary.py collect`）が出した注釈。同じ内容が Actions の画面の Summary にもある（人が見る所）
- 注釈の無い job（checkout・setup で落ちた、`run-logged.sh` を通していない step）は、落ちた step の名前とログの取り方が出る。そこからログを読む → `gh api repos/TBSten/katachi/actions/jobs/<job id>/logs`

## workflow を足す・直すとき

- job の `run:` で落ちうるコマンドは `.github/scripts/run-logged.sh <コマンド>` を頭に付ける（出力と終了コードを `$RUNNER_TEMP/ci-logs/` に残す。動きは変えない）
- job の最後に `Failure summary` step（`if: ${{ failure() }}`、`python3 .github/scripts/ci_failure_summary.py collect`）を足す
- 仕組みの本体とテスト: `.github/scripts/ci_failure_summary.py`・`test_ci_failure_summary.py`
- まだ入れていない workflow: benchmark-pr・bench-variance・gradle-profiler・publish・review-level-label・pr-labels・diff-report・docs（公開用）・cli-smoke（足すなら上の 2 つ）

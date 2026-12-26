#!/usr/bin/env bash
# コマンドをそのまま実行し、出力と終了コードを $RUNNER_TEMP/ci-logs/ にも残す。
#
#   run: .github/scripts/run-logged.sh ./gradlew check --stacktrace
#
# job の最後の `ci_failure_summary.py collect`（`if: failure()`）が、ここに残った記録のうち
# 終了コードが 0 でないものから「なぜ落ちたか」だけを取り出し、Actions のサマリーと注釈に出す。
# コマンドの動きは変えない（出力はそのまま流れ、終了コードもそのまま返る）。
set -o pipefail
dir="${CI_LOG_DIR:-${RUNNER_TEMP:-/tmp}/ci-logs}"
mkdir -p "${dir}"
n=$(find "${dir}" -name '*.cmd' | wc -l | tr -d ' ')
base="${dir}/$(printf '%03d' "${n}")"
printf '%s\n' "$*" > "${base}.cmd"
"$@" 2>&1 | tee "${base}.log"
code=${PIPESTATUS[0]}
echo "${code}" > "${base}.exit"
exit "${code}"

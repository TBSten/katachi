"""prerelease の手順の一覧（骨組みの「何を・どの順で・どこで・何をもって終わりとするか」）。

`workflow.py` がこれを読んで、順序・待ち・排他・完了の条件を決める。手順を足す・直すときに書き換えるのはここと
SKILL.md（人が読む説明）・prerelease-check-list.md（記入欄）の 3 か所で、食い違いは `workflow.py lint` が出す。

種別（kind）:
  script … 判断のいらない手順。`workflow.py run` が走らせ、終了コードで通った・落ちたが決まる
  hybrid … script が材料を作り、AI が材料を読んで判断する手順。`run` で材料を作り、`brief` → AI → `done`
  ai     … 材料の script が無い手順（skill や subagent に任せる）。`brief` → AI → `done`

場所（where）:
  any … クラウドでも Mac でも回せる
  mac … Mac だけ（実 IDE・Android Studio・外部リポジトリの Gradle）。クラウドでは `handoff` で Mac への依頼書を書く

ここは標準ライブラリだけ・データだけ（処理は workflow.py）。
"""
from dataclasses import dataclass

# コマンドの引数で使える置き換え:
#   {py} この python / {scripts} scripts/ の絶対パス / {repo} リポジトリの直下 / {rd} .local/release-v<版>
#   {tmp} {rd}/tmp / {work} {rd}/tmp/workflow
# 引数 1 つが次のものと等しいときは、複数の引数に広がる:
#   {base_args}   基準を `--base <tag>` で渡す（指定が無ければ空）
#   {gradle_flags} run-ci-checks.py と同じ Gradle の旗（cache をほかのビルドと取り合わない）
BASE_ARGS = "{base_args}"
GRADLE_FLAGS = "{gradle_flags}"


@dataclass(frozen=True)
class Cmd:
    argv: tuple
    stdout_to: str | None = None   # 標準出力をここへ書く（ログにも写す）
    cwd: str | None = None
    ok_codes: tuple = (0,)         # 通ったとみなす終了コード
    stop_on_fail: bool = True      # 落ちたら続きの Cmd を走らせない
    detach: bool = False           # 背景で起動し続ける（配信など）。ready_url が答えるまで待つ
    ready_url: str | None = None


@dataclass(frozen=True)
class Step:
    id: str
    title: str
    kind: str                       # script | hybrid | ai
    where: str = "any"              # any | mac
    needs: tuple = ()               # これが done になってから（失敗・スキップでは足りない）
    after: tuple = ()               # これが終わってから（失敗・スキップ・Mac に預けた、でもよい。順序だけ）
    locks: tuple = ()               # "gradle" 同士・"display" 同士は同時に走らせない
    cmds: tuple = ()
    artifact: str | None = None     # {rd} 直下の成果物（`*` を含めば glob）。done の条件
    material: str | None = None     # {rd} からの材料（hybrid・AI に渡す）
    checklist: str | None = None    # prerelease-check-list.md の節の番号
    skill: str | None = None        # 先に呼ぶ skill
    refs: tuple = ()                # references/ の下
    decisions: tuple = ()           # decisions/ の下（README.md は常に）
    parts: tuple = ()               # subagent を並列に分ける区分
    judge: str = ""                 # AI が判断すること（1〜3 文。詳しくは SKILL.md の節）
    fail_priority: int = 0          # script が落ちたときの警告の priority（0 = 警告にしない。材料が出なかっただけ）
    touched_after_material: bool = False   # done の前に artifact が材料より新しいこと（script が下書きを書く手順）
    refresh_after: tuple = ()       # これが後で終わったら、この材料は古い（再実行）
    model: str = ""                 # subagent に任せるときのモデル（SKILL.md の指定）
    note: str = ""


def _s(py_script, *args):
    return ("{py}", "{scripts}/" + py_script) + args


STEPS = (
    Step("1", "前提チェック", "script",
         cmds=(Cmd(_s("prepare.py")),),
         artifact="prerelease-check-list.md", checklist="1",
         decisions=("process.md",),
         note="`workflow.py start` が走らせる（作業場所をここで作る）。STOP のときは利用者に確認して `start --force`"),
    Step("2", "日本語ドキュメントの英語への翻訳同期", "ai", needs=("1",), checklist="2",
         skill="translate-ja-en",
         judge="translate-ja-en skill を実行し、訳し直しが要る組が残っていないこと（`list-targets.py`）を確かめる。"),
    Step("3", "公開範囲（可視性）のチェック", "hybrid", needs=("1",), checklist="3",
         cmds=(Cmd(_s("list-public-api.py", "--release-dir", "{rd}", BASE_ARGS)),),
         artifact="visibility-check.md", touched_after_material=True,
         refs=("visibility.md",), decisions=("api.md",),
         parts=("public", "internal-api", "experimental-api"),
         judge="区分ごとの subagent が、公開 API の 1 件ごとに妥当かを判断する（直させない）。要検討を visibility-check.md に書く。"),
    Step("4", "リリースノート", "hybrid", needs=("1",), checklist="4",
         cmds=(Cmd(_s("release-note-material.py", "--files", BASE_ARGS), stdout_to="{tmp}/release-note-material.txt"),),
         material="tmp/release-note-material.txt", artifact="release-note.md",
         refs=("release-note.md",),
         judge="材料から、利用者への影響を中心に英語で release-note.md を書く（見出しは書かず先頭に版の badge、詳細は <details>）。"),
    Step("5", "実装・挙動とドキュメントの不整合", "ai", needs=("1",), checklist="5",
         skill="check-docs-against-impl", artifact="docs-vs-impl.md",
         refs=("docs-vs-impl.md",), decisions=("docs.md",),
         judge="check-docs-against-impl skill を直前のタグ基準で走らせ、結果を docs-vs-impl.md にまとめる。"),
    Step("6-1", "ビルドと配信（generateApiDocs → pnpm build → pnpm preview）", "script", needs=("2",),
         after=("10-5",), locks=("gradle",), checklist="6", fail_priority=8,
         cmds=(Cmd(("./gradlew", "generateApiDocs", GRADLE_FLAGS), cwd="{repo}"),
               Cmd(("pnpm", "install", "--frozen-lockfile"), cwd="{repo}/docs"),
               Cmd(("pnpm", "run", "build"), cwd="{repo}/docs"),
               Cmd(("pnpm", "preview"), cwd="{repo}/docs", detach=True, ready_url="http://localhost:4321/katachi/")),
         refs=("site-crawl.md",),
         note="配信は 9-2 が終わるまで止めない（`report` が止める）。4321 番を使う"),
    Step("6", "ドキュメントサイトと API リファレンスの巡回", "ai", needs=("6-1",), checklist="6",
         artifact="site-crawl.md", refs=("site-crawl.md",), decisions=("docs.md",),
         parts=("en", "ja", "api-docs"), model="sonnet",
         judge="区分ごとの subagent（sonnet）が Playwright で全ページを巡回する（直させない）。結果は site-crawl.md と screenshots/。"),
    Step("8", "CI と同等のチェック", "script", needs=("1",), locks=("gradle",), checklist="8", fail_priority=10,
         cmds=(Cmd(_s("run-ci-checks.py", "--release-dir", "{rd}")),),
         artifact="ci-checks.md", decisions=("environment.md",), refs=("ci-checks.md",)),
    Step("10-1", "IDE プラグインの nightly 相当", "script", where="mac", after=("8",), locks=("gradle",),
         checklist="10", fail_priority=10,
         cmds=(Cmd(_s("run-ide-plugin-nightly.py", "--release-dir", "{rd}")),),
         artifact="ide-plugin-nightly.md", refs=("ide-plugin-nightly.md",), decisions=("ide-plugin.md", "environment.md")),
    Step("10-2", "IDE プラグインの E2E（実 IDE の smoke）", "script", where="mac", after=("10-1",),
         locks=("gradle", "display"), checklist="10", fail_priority=10,
         cmds=(Cmd(_s("run-ide-plugin-e2e.py", "--release-dir", "{rd}")),),
         artifact="ide-plugin-e2e.md", refs=("ide-plugin-nightly.md",), decisions=("ide-plugin.md", "environment.md")),
    Step("10-3", "配る zip（版・説明文・change-notes）", "script", needs=("1",), checklist="10",
         cmds=(Cmd(_s("check-ide-plugin-zip.py", "--release-dir", "{rd}", BASE_ARGS)),),
         artifact="ide-plugin-zip.md", refs=("ide-plugin-nightly.md",), decisions=("ide-plugin.md",),
         note="zip を組まずにソースで見る（組み立ては CI の ide-plugin-check.yml と publish.yml）。食い違いは priority 8"),
    Step("10-4", "IDE プラグインの文言の日英", "hybrid", checklist="10", needs=("1",),
         cmds=(Cmd(_s("list-ide-plugin-texts.py", BASE_ARGS, "--out", "{tmp}/ide-plugin-texts.md")),),
         material="tmp/ide-plugin-texts.md", artifact="ide-plugin-texts.md",
         refs=("ide-plugin-nightly.md",), decisions=("ide-plugin.md",), model="sonnet",
         judge="候補ごとに、画面に出る直し忘れか意図した英語かを subagent（sonnet）に判定させる（直させない）。"),
    Step("10-5", "Android Studio での E2E", "script", where="mac", after=("10-2",), locks=("gradle", "display"),
         checklist="10", fail_priority=10,
         cmds=(Cmd(_s("run-ide-plugin-e2e.py", "--release-dir", "{rd}", "--android-studio")),),
         artifact="ide-plugin-android-studio.md", refs=("ide-plugin-nightly.md",), decisions=("ide-plugin.md", "environment.md")),
    Step("10-6", "IDE の画面の網羅率", "hybrid", checklist="10", needs=("1",), refresh_after=("10-2",),
         cmds=(Cmd(_s("check-ide-screens.py", "--release-dir", "{rd}", BASE_ARGS), ok_codes=(0, 1)),),  # 1 = 表と実物の食い違い（A）。材料は書かれている
         material="tmp/ide-screens-material.md", artifact="ide-plugin-screens.md",
         refs=("ide-plugin-nightly.md",), decisions=("ide-plugin.md",),
         judge="表と実物の食い違い（A）を直し、基準から変わった行に絵があるかを見る。オーケストレータが自分でやる。priority 5 は軽微の内訳に件数だけ。"),
    Step("10-7", "ドキュメント用の IDE 画像の撮り直し", "hybrid", where="mac", needs=("1",), after=("10-2",), checklist="10",
         cmds=(Cmd(_s("collect-ide-screenshots.py", "--release-dir", "{rd}"), ok_codes=(0, 1)),),  # 1 = 表とディレクトリの食い違い（A）。材料は書かれている
         material="tmp/ide-screenshots-material.md", artifact="ide-plugin-screenshots.md",
         refs=("ide-plugin-nightly.md",), decisions=("ide-plugin.md",),
         judge="材料の食い違い（A、priority 5）を直し、10-2 と renderPreview の元の絵が build にあるときだけ `collect-ide-screenshots.py --collect` で画像を置いて撮った版を上げる。置いた画像はタグより前にマージする修正 PR に入れる。"),
    Step("9-1", "インストールキット", "script", after=("8", "6-1", "10-5"), locks=("gradle",), checklist="9",
         fail_priority=10,
         cmds=(Cmd(("sh", "{scripts}/build-katachi-cli.sh")),
               Cmd(("sh", "{scripts}/check-install-kit-smoke.sh"), stop_on_fail=False),
               Cmd(("sh", "{scripts}/check-install-kit.sh", "--release-dir", "{rd}", "--skip-publish"))),
         artifact="install-kit.md", refs=("install-kit.md",), decisions=("install.md", "environment.md"),
         note="先に katachi コマンドを組み（build-katachi-cli.sh）、スモーク → fixture 16 種の順"),
    Step("9-2", "インストールの統合テスト（手順書どおりに導入）", "ai", where="mac", needs=("9-1",), after=("6-1",),
         checklist="9", artifact="install-e2e.md", refs=("install-kit.md", "install-kit-e2e-brief.md"),
         decisions=("install.md",), parts=("ja", "en", "手順書のレビュー"), model="opus",
         judge="subagent（opus）が手順書（ja / en）どおりに実在のプロジェクトの写しへ導入し、もう 1 体が手順書・katachi コマンド・チェックリストの食い違いを読む。"),
    Step("9-3", "skill を弱いモデルで測る", "ai", needs=("9-1",), checklist="9",
         artifact="skill-eval.md", refs=("skill-eval.md",), decisions=("install.md",),
         judge="skill-eval.py で claude の分を測る。codex・agy の分は Mac で 1 本ずつ。測るだけ（落ちた行が 2 本続いたときに初めて skill を磨く）。"),
    Step("11", "ドキュメントのルール適合", "ai", needs=("1",), checklist="11",
         artifact="docs-rules.md", refs=("docs-rules.md",), decisions=("docs.md",),
         judge="1 体目がチェックリストを作り、ページのまとまりごとの subagent が並列に照合する（直さず報告）。Review に登録する前に decisions.py match --drop。"),
    Step("12", "benchmark の棚卸し", "hybrid", needs=("1",), checklist="12",
         cmds=(Cmd(_s("check-benchmark.py", "--release-dir", "{rd}", BASE_ARGS)),),
         material="tmp/benchmark-material.md", artifact="benchmark.md",
         refs=("benchmark.md",), decisions=("benchmark.md",),
         judge="対応表の行ごとに足りているか（範囲）・倍率（数値）・履歴が main の先頭まで続いているか（鮮度）を見る。オーケストレータが自分でやる。"),
    Step("13", "探索的検証", "ai", needs=("9-1",), checklist="13",
         artifact="exploratory-*.md", refs=("exploratory.md",), decisions=("process.md",),
         judge="チャーター（references/exploratory/）ごとの subagent が、配布物だけを入口に 45〜60 分ずつ並列に触る。発見は再現手順が書けるものだけ。IDE plugin は Mac で人が触る。"),
    Step("14", "katachi skill の版チェック", "hybrid", needs=("1",), checklist="14",
         cmds=(Cmd(_s("check-skill-version.py", "--release-dir", "{rd}", BASE_ARGS)),),
         material="tmp/skill-version-material.md", artifact="skill-version.md",
         refs=("skill-version.md",), decisions=("install.md", "process.md"), model="sonnet（行が多いとき、区分ごとに）",
         judge="古いもの・新しいもの・タイミングを見る。skills/katachi/ 宛ては聞かずに直し、タグより前にマージする。"),
    Step("15", "サンプルの点検", "hybrid", needs=("1",), checklist="15",
         cmds=(Cmd(_s("check-sample-coverage.py", "--release-dir", "{rd}", BASE_ARGS)),),
         material="tmp/sample-coverage-material.md", artifact="sample-coverage.md",
         refs=("sample-coverage.md",), decisions=("process.md",), parts=("jvm", "android", "kmp", "custom-processor"), model="sonnet（見本としての分）。新しい機能の分が割れるときだけ opus 1 体",
         judge="新しい機能の分はオーケストレータ（割れるなら opus 1 体）、見本としての分はサンプルごとの subagent（sonnet）が見る。直しはタグより前にマージする。"),
    Step("16", "影響コンポーネントごとの検証の網羅", "hybrid", needs=("1",), checklist="16",
         cmds=(Cmd(_s("check-component-coverage.py", "--release-dir", "{rd}", BASE_ARGS), ok_codes=(0, 1)),),  # 1 = 表と実物の食い違い（A）
         material="tmp/component-coverage-material.md", artifact="component-coverage.md",
         refs=("component-coverage.md",), decisions=("process.md",),
         judge="コンポーネントごとに、今回変わったことを確かめるテスト・サンプル・絵・ベンチ・探索が揃っているかを見る。オーケストレータが自分でやる。A は priority 5、要確認の行は priority 6、`未整備` の一覧は TODO.html の「2. 判断してほしい」に載せる。"),
)

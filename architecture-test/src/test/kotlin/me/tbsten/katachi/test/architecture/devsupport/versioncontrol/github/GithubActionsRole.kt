package me.tbsten.katachi.test.architecture.devsupport.versioncontrol.github

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.githubActions() = "GithubActions".role {
    title = "CI"
    summary = "GitHub Actions のワークフローと、そこから呼ばれるスクリプト・設定"
    example("ci.yml", "check・サンプルのビルド・IDE プラグイン・ベンチマークを push と pull request のたびに回す")
    example("check-kotlin-versions.sh", "サンプルとルートの Kotlin バージョンの一致を見る")
    example("benchmark-pr.yml", "perf ラベルの付いた pull request を base と同じランナーで比べる")
    example("diff-report.yml", "pull request ごとに katachiDiff の Markdown をコメントとして貼る（中身は actions/ の action）")
    example("pr.py", "コミット・push・pull request の作成（あれば更新）・ラベル・assignee までを 1 回で行う")
    example("impact-components.json", "影響コンポーネントの台帳。labels.json・pr.schema.json の component・バッジはここから pr.py が作る")
    example("pr-labels.yml", "pull request に規模のラベルを付け、labels.json のラベルを GitHub にそろえる")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        // The one place the impact components are written (name, color, description). pr.py makes
        // `.github/labels.json`, the component list of `pr.schema.json` and the badges from it.
        "impact-components.json".file()
        ".github" {
            "workflows" / "*.yml".file()
            "labels.json".file()
            // The size and review labels, written by hand; pr.py puts them after the impact labels.
            "labels.extra.json".file()
            "scripts" / "*.sh".file()
            "scripts" / "*.py".file()
            // What a script reads as its input format (pr.py checks the pull request JSON with it).
            "scripts" / "*.schema.json".file()
        }
    }
}

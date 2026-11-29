package me.tbsten.katachi.test.architecture.library.integrations.githubactions

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.compositeAction() = "CompositeAction".role {
    title = "配布する GitHub Action"
    summary = "利用者のリポジトリから `TBSten/katachi/<名前>@<版>` で使う composite action と、そこから呼ぶスクリプト"
    description = """
        `uses:` のパスを短くするため、action はリポジトリ直下のディレクトリに 1 つずつ置きます。
        katachi 自身の workflow（`.github/workflows/`）もここの action を `./<名前>` で使い、
        最初の利用者と使い方の例を兼ねます。
    """.trimIndent()
    example("diff-report/action.yml", "pull request の base...head で katachiDiff を回し、コメントの Markdown を artifact に置く")
    example("diff-report-comment/action.yml", "diff-report が置いたコメントを pull request に貼り直す")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.Actions)
    layout {
        "diff-report" {
            "action.yml".file()
            "*.py".file()
        }
        "diff-report-comment" {
            "action.yml".file()
            "*.sh".file()
        }
    }
}

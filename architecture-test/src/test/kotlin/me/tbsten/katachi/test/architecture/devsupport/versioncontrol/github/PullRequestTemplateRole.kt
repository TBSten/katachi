package me.tbsten.katachi.test.architecture.devsupport.versioncontrol.github

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.pullRequestTemplate() = "PullRequestTemplate".role {
    title = "PR テンプレート"
    summary = "GitHub で pull request を作るときに本文へ入る枠（チケット・影響範囲・詳細）"
    example("pull_request_template.md", "影響範囲を CONTRIBUTING の「影響範囲を書く」の形で書く枠")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        ".github" / "pull_request_template.md".file()
    }
}

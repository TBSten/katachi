package me.tbsten.katachi.test.architecture.devsupport.versioncontrol.github

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.issueTemplate() = "IssueTemplate".role {
    title = "Issue テンプレート"
    summary = "GitHub で issue を立てるときに出る入力フォームの定義"
    example("bug_report.yml", "不具合の報告フォーム")
    example("feature_request.yml", "機能の要望フォーム")
    example("config.yml", "テンプレートを選ぶ画面の設定（白紙の issue を許すか、ドキュメントへのリンク）")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        ".github" / "ISSUE_TEMPLATE" / "*.yml".file()
    }
}

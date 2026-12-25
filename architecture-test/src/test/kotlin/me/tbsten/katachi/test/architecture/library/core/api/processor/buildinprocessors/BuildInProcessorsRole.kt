package me.tbsten.katachi.test.architecture.library.core.api.processor.buildinprocessors

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.KATACHI_MAIN_PACKAGE
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents
import me.tbsten.katachi.test.architecture.konsist.LayerDependency

private val builtInProcessors = setOf(
    "check",
    "docs",
    "template",
    "diff",
    "resolve",
    "report",
)

fun DeclarationContainerScope.buildInProcessors() = "BuildInProcessors".role {
    title = "組み込みの processor"
    summary = "katachi が最初から持っている processor。検査・ドキュメント・テンプレート・差分レポート・Role の問い合わせ・SARIF 出力"
    description = """
        katachi が最初から持っている processor です。1つの定義から、検査（check）・ドキュメント（docs）・テンプレート（template）・差分レポート（diff）・パスに合致する Role の問い合わせ（resolve）・レポート出力（report）を行います。
    """.trimIndent()

    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CoreCheck, ScopeOfImpactComponent.CoreKatachiDocs, ScopeOfImpactComponent.CoreKatachiTemplate, ScopeOfImpactComponent.CoreKatachiDiff, ScopeOfImpactComponent.CoreKatachiResolveRole)
    layout {
        "katachi" {
            builtInProcessors.forEach { builtInProcessor ->
                mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / builtInProcessor / "**" / "*".ktFile()
            }

            mainSourceSet / "resources" / "META-INF" / "katachi" / "version.properties".file()
        }
    }

    buildInProcessorsFileContent()
}

private fun RoleScope.buildInProcessorsFileContent() = ktFileContent {
    `package`(matchingDirectory)
    fileAnnotation("JvmName(\"AssertKt\")")
    fileAnnotation("JvmMultifileClass")
    LayerDependency.import()
    allow(anythingElse)
}

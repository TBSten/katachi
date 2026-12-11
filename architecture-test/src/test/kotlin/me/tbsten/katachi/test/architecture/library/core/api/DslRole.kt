package me.tbsten.katachi.test.architecture.library.core.api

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

fun DeclarationContainerScope.dsl() = "Dsl".role {
    title = "定義の DSL"
    summary = "`architecture { }`・`group`・`role`・`layout` など、定義を書くための語"
    description = """
        利用者がアーキテクチャ定義を書くときに使う DSL です。`architecture { }` の中で group と role を宣言し、`layout { }` でファイルの置き場所、`ktFile()` や `file()` でファイルの選び方を書きます。
        `dsl` パッケージとその下に置きます。katachi のほかのパッケージのうち、使ってよいのは `util` だけです。
    """.trimIndent()

    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CoreDsl)

    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "dsl" / "**" / "*".ktFile()
        }
    }

    dslFileContent()
}

private fun RoleScope.dslFileContent() = ktFileContent {
    `package`(matchingDirectory)
    // The well-known metadata keys are split over several files but keep one JVM class, WellKnownMetadataKt.
    fileAnnotation("JvmName(\"WellKnownMetadataKt\")")
    fileAnnotation("JvmMultifileClass")

    LayerDependency.import()

    // TODO できれば class ? interface ? に @KatachiDsl を強制するルールがあると良さそう
    allow(anythingElse)
}

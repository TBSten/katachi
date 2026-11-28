package me.tbsten.katachi.test.architecture.library.core.api

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.KATACHI_MAIN_PACKAGE
import me.tbsten.katachi.test.architecture.konsist.LayerDependency

fun DeclarationContainerScope.dsl() = "Dsl".role {
    title = "TODO"
    summary = "TODO"
    description = """
        TODO
    """.trimIndent()

    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "dsl" / "**" / "*".ktFile()
        }
    }

    dslFileContent()
}

private fun RoleScope.dslFileContent() = ktFileContent {
    `package`(matchingDirectory)

    LayerDependency.import()

    // TODO できれば class ? interface ? に @KatachiDsl を強制するルールがあると良さそう
    allow(anythingElse)
}

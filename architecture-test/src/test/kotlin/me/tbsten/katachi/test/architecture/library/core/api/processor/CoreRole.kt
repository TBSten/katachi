package me.tbsten.katachi.test.architecture.library.core.api.processor

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.KATACHI_MAIN_PACKAGE

@OptIn(ExperimentalKatachiApi::class)
fun DeclarationContainerScope.core() = "Core".role {
    title = "TODO"
    summary = "TODO"
    description = """
        TODO
    """.trimIndent()

    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "processor" / "*".ktFile()
        }
    }

    coreFileContent()
}

@OptIn(ExperimentalKatachiApi::class)
private fun RoleScope.coreFileContent() = ktFileContent {
    `package`(matchingDirectory)

    // TODO import
    `import`("**")

    allow(anythingElse)
}

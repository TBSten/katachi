package me.tbsten.katachi.test.architecture.library.core.api

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.KATACHI_MAIN_PACKAGE

@OptIn(ExperimentalKatachiApi::class)
fun DeclarationContainerScope.exceptions() = "Exceptions".role {
    title = "TODO"
    summary = "TODO"
    description = """
        TODO
    """.trimIndent()

    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "Exceptions".ktFile()
        }
    }

    exceptionsFileContent()
}

@OptIn(ExperimentalKatachiApi::class)
private fun RoleScope.exceptionsFileContent() = ktFileContent {
    `package`(matchingDirectory)

    allow(abstract, `class`, "Katachi*Exception")
        .primaryConstructor(
            "message: String",
            "cause: Throwable? = null",
        ).superclass("*Exception")
}

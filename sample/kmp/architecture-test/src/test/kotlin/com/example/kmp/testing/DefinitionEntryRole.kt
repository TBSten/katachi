@file:OptIn(ExperimentalKatachiApi::class)

package com.example.kmp.testing

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.definitionEntry() = "DefinitionEntry".role {
    title = "Definition entrypoint"
    summary = "ProjectArchitecture.kt, which only calls the group functions and belongs to no layer"
    description = """
        The entrypoint of the definition, written in the katachi DSL. `ProjectArchitecture.kt`
        holds `projectArchitecture` and only calls the group functions, so it stays short no
        matter how many roles the app grows. Where each group and role lives is the business of
        the GroupDefinition and RoleDefinition roles.

        It sits in a dedicated `:architecture-test` module because this is KMP. katachi is a JVM
        library, and the other modules of this build are KMP with only Android and iOS, so there
        is no `commonTest` anywhere to hold the definition. Preparing one `kotlin("jvm")` module
        is also the shape katachi recommends. Its package cannot be derived from the module path
        (applied as is it would become `com/example/kmp/architectureTest`), so the roles of this
        module write `com/example/kmp` directly.

        The extension functions of the definition must not be `inline`. katachi takes the
        declaration site from the stack trace, so inlining would point at a line in the
        caller's file that nobody wrote. `ProjectArchitectureSpec` guards this by reading that
        line back.
    """.trimIndent()
    example("ProjectArchitecture.kt", "The entry point of the definition")
    // A change to the definition changes what every check and page says, so katachiDiff
    // puts it at the top of the heat.
    diffWeight = 10.0
    layout {
        "architecture-test" {
            testSourceSet / kotlin / "com/example/kmp" / "ProjectArchitecture".ktFile()
        }
    }
}

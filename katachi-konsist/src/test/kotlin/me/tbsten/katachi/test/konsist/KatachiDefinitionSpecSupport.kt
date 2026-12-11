@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.ArchitectureScope
import me.tbsten.katachi.dsl.GroupScope
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konsist.katachi.KatachiDefinitionConfig
import me.tbsten.katachi.konsist.katachi.KatachiDefinitionRoleConfig
import me.tbsten.katachi.konsist.katachi.KatachiInvalidDefinitionArgumentException
import me.tbsten.katachi.konsist.katachi.katachiDefinition

// The fixture project and the runs that KatachiDefinitionSpec, KatachiDefinitionOptionsSpec and KatachiDefinitionBorrowSpec share.

internal const val SOURCE = "architecture-test/src/test/kotlin/com/example"

internal const val ENTRY = """
package com.example

import com.example.api.apiGroup
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture

@OptIn(ExperimentalKatachiApi::class)
val projectArchitecture: Architecture = architecture { apiGroup() }
"""

internal const val API_GROUP = """
package com.example.api

import me.tbsten.katachi.dsl.DeclarationContainerScope

fun DeclarationContainerScope.apiGroup() = "Api".group { controller() }
"""

internal const val CONTROLLER_ROLE = """
package com.example.api

import me.tbsten.katachi.dsl.DeclarationContainerScope

fun DeclarationContainerScope.controller() = "Controller".role { }

private fun helper() = Unit
"""

internal val RECOMMENDED_FILES: Array<Pair<String, String>> = arrayOf(
    "$SOURCE/ProjectArchitecture.kt" to ENTRY,
    "$SOURCE/ProjectArchitectureTest.kt" to "package com.example\n\nclass ProjectArchitectureTest\n",
    "$SOURCE/api/ApiGroup.kt" to API_GROUP,
    "$SOURCE/api/ControllerRole.kt" to CONTROLLER_ROLE,
)

internal fun List<Violation>.unsatisfiedPaths(): List<String> = filterIsInstance<UnsatisfiedFileConstraint>().map { it.path }.distinct()

/**
 * One run of the check over a throwaway project holding [sources] (a later pair of the same path
 * replaces an earlier one), with `katachiDefinition()` as the whole definition.
 *
 * The call is written here, not in a shared wrapper: its declaration site is the first frame outside
 * katachi, and [KatachiInvalidDefinitionArgumentException] reports it.
 */
internal fun definitionRun(
    vararg sources: Pair<String, String>,
    rootPackage: String = "com.example",
    moduleDir: String = "architecture-test",
    name: String = "KatachiDefinition",
    entry: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    group: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    role: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    architectureTest: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    additional: GroupScope.(KatachiDefinitionConfig) -> Unit = {},
    withFileConstraintCheck: Boolean = true,
): List<Violation> = fixtureProject(*sources.toMap().toList().toTypedArray()) { root ->
    val projectArchitecture = architecture {
        files = wholeTree()
        "Fixture".role { layout { "gradlew".file() } }
        katachiDefinition(
            rootPackage = rootPackage,
            moduleDir = moduleDir,
            name = name,
            entry = entry,
            group = group,
            role = role,
            architectureTest = architectureTest,
            additional = { additional(contextOf<KatachiDefinitionConfig>()) },
        )
    }
    if (withFileConstraintCheck) {
        projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
    } else {
        projectArchitecture.validate(RealFileSystem(root))
    }
}

/**
 * One run of the check over a throwaway project holding [sources], with [definition] written in
 * the architecture beside a role for the fixture's own `gradlew`. Returns the architecture too,
 * so a test can read the roles it declared.
 */
internal fun borrowRun(
    vararg sources: Pair<String, String>,
    definition: ArchitectureScope.() -> Unit,
): Pair<Architecture, List<Violation>> = fixtureProject(*sources.toMap().toList().toTypedArray()) { root ->
    val projectArchitecture = architecture {
        files = wholeTree()
        "Fixture".role { layout { "gradlew".file() } }
        definition()
    }
    projectArchitecture to projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
}

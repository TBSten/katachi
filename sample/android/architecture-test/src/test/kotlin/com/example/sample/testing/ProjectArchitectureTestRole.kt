@file:OptIn(ExperimentalKatachiApi::class)

package com.example.sample.testing

import com.example.sample.forbiddenContents
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.konsist.katachi.katachiDefinition

fun DeclarationContainerScope.projectArchitectureTest() =
    katachiDefinition.architectureTest(rootPackage = "com.example.sample", name = "ProjectArchitectureTest") {
        title = "Architecture test"
        summary = "The single JUnit test that runs the definition, kept in src/test/kotlin of :architecture-test"
        description = """
            The test that checks the whole project through the definition written here: a single
            JUnit test that calls `projectArchitecture.assert()`. This is the only test a project
            adopting katachi writes. The tests in which a feature module checks its own ViewModel
            are a different role (feature test) and live in each feature's `src/test`.

            Files named `*Test.kt` directly under the package (outside the group directories) are
            this role. That tells them apart from the architecture definition roles in the same
            module: putting a test in a group directory gives an `[UnexpectedFile]`, and conversely a
            definition helper cannot be placed next to the test.
        """.trimIndent()
        forbiddenContents = """
            Tools used from tests. Stand-in implementations handed to other modules' tests belong to
            the fake role of `:testing`, and cannot be exposed from `src/test`.
        """.trimIndent()
        example("ProjectArchitectureTest", "The only test a user writes")
    }

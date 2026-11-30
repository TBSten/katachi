@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.string.shouldContain
import java.io.File
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.KatachiArchitectureAssertionError
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintSubject
import me.tbsten.katachi.dsl.LayoutDirectoryScope
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konture.KontureConstraintScope
import me.tbsten.katachi.konture.konture
import me.tbsten.katachi.test.baseline.assertWithBaselineForTest

/**
 * Records a baseline over [before], rewrites the file to [after] and checks again, answering
 * with the failure the second run has to end in.
 *
 * The baseline starts empty, as a project that has just written `baseline()` has it, so that the
 * record run finds nothing missing.
 */
internal fun recordThenBreak(
    before: String,
    after: String,
    recorded: String,
    block: KontureConstraintScope.() -> Unit,
): KatachiArchitectureAssertionError = recordThenBreakUnder(before, after, recorded) { "規約".konture { block() } }

/** [recordThenBreak] with the constraints of `src/` written out, for a spec about how they are named. */
internal fun recordThenBreakUnder(
    before: String,
    after: String,
    recorded: String,
    constraints: LayoutDirectoryScope.() -> Unit,
): KatachiArchitectureAssertionError = fixtureProject(
    "src/Models.kt" to before,
    "katachi-baseline.json" to EMPTY_BASELINE,
) { root ->
    val projectArchitecture = baselineArchitecture(constraints)
    projectArchitecture.assertWithBaselineForTest(RealFileSystem(root), FileConstraintCheck(), update = true)
    val recordedBaseline = File(root, "katachi-baseline.json").readText()

    File(root, "src/Models.kt").writeText(after)
    val failure = shouldThrow<KatachiArchitectureAssertionError> {
        projectArchitecture.assertWithBaselineForTest(RealFileSystem(root), FileConstraintCheck())
    }
    // Checked after the second run, so that a name shared by both declarations shows up as the
    // run that should have failed and did not.
    recordedBaseline shouldContain "\"declaration\": \"$recorded\""
    failure
}

internal fun baselineArchitecture(constraints: LayoutDirectoryScope.() -> Unit): Architecture = architecture {
    files = wholeTree()
    baseline()
    "domain".group {
        "UseCase".role {
            layout {
                "gradlew".file()
                "katachi-baseline.json".file()
                "src" {
                    "*.kt".file()
                    constraints()
                }
            }
        }
    }
}

internal fun KatachiArchitectureAssertionError.rejectedDeclarations(): List<String?> =
    violations.filterIsInstance<UnsatisfiedFileConstraint>().map { it.declaration }

/** A rule of a backend of one's own that rejects `User.id` once it is deprecated. */
internal fun deprecatedUserIds(subject: FileConstraintSubject): List<FileConstraintFailure> =
    subject.files.filter { File("${subject.projectRoot}/$it").readText().contains("@Deprecated") }
        .map { FileConstraintFailure(it, declaration = "User.id") }

internal val EMPTY_BASELINE: String = """
    {
      "version": 1,
      "checks": {}
    }
""".trimIndent() + "\n"

internal val MODELS_WITH_VAR_USER_ID: String = """
    package com.example

    class User {
        var id: String = ""
    }

    class Order {
        val id: String = ""
    }
""".trimIndent() + "\n"

internal val MODELS_WITH_VAR_ORDER_ID: String = """
    package com.example

    class User {
        val id: String = ""
    }

    class Order {
        var id: String = ""
    }
""".trimIndent() + "\n"

internal val SCREENS_WITH_INTERNAL_HOME_STATE: String = """
    package com.example

    class HomeScreen {
        internal class State
    }

    class DetailScreen {
        class State
    }
""".trimIndent() + "\n"

internal val SCREENS_WITH_INTERNAL_DETAIL_STATE: String = """
    package com.example

    class HomeScreen {
        class State
    }

    class DetailScreen {
        internal class State
    }
""".trimIndent() + "\n"

internal val USE_CASES_WITH_INTERNAL_GET_USER: String = """
    package com.example

    class GetUser {
        internal fun invoke() = Unit
    }

    class GetOrder {
        fun invoke() = Unit
    }
""".trimIndent() + "\n"

internal val USE_CASES_WITH_INTERNAL_GET_ORDER: String = """
    package com.example

    class GetUser {
        fun invoke() = Unit
    }

    class GetOrder {
        internal fun invoke() = Unit
    }
""".trimIndent() + "\n"

internal val USER_WITH_VAR_ID: String = """
    package com.example

    class User {
        var id: String = ""
    }
""".trimIndent() + "\n"

internal val USER_WITH_DEPRECATED_ID: String = """
    package com.example

    class User {
        @Deprecated("use key")
        val id: String = ""
    }
""".trimIndent() + "\n"

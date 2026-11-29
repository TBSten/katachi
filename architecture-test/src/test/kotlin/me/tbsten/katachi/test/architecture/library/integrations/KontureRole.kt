package me.tbsten.katachi.test.architecture.library.integrations

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

private const val KONTURE_MAIN_PACKAGE: String = "me/tbsten/katachi/konture"

fun DeclarationContainerScope.kontureModule() = "Konture".role {
    title = "Konture 連携 (katachi-konture)"
    summary = "konture { } を layout { } の中に書けるようにする。katachi の public な面だけに乗る"
    description = """
        katachi の public な面だけに乗ります。`katachi-konture/build.gradle.kts` で `@ExperimentalKatachiApi` だけに opt-in し、`@InternalKatachiApi` には opt-in しないことで、ビルドが強制しています。
    """.trimIndent()
    example("Konture.kt", "\"...\".konture { } の入口")
    example("KontureConstraintScope.kt", "Konture の規則の入口 files / classes / functions / properties")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.Konture)
    layout {
        "katachi-konture" {
            mainSourceSet / kotlin / KONTURE_MAIN_PACKAGE / "*".ktFile()
            mainSourceSet / kotlin / KONTURE_MAIN_PACKAGE / "internal" / "*".ktFile()
        }
    }
    packageMatchesDirectory()
}

// Written here rather than in a shared file: katachi captures the first frame outside itself as
// the declaration site of a `konsist { }`, of a `ktFileContent { }` and of each line in it, so a
// shared wrapper would make every role that declares these rules report the same line.
private fun RoleScope.packageMatchesDirectory() =
    ktFileContent {
        `package`(matchingDirectory)
        // No layer comes after this one, and what of katachi it may reach is the build's opt-in (see `katachi-konture/build.gradle.kts`).
        `import`("**")
        // The one file reading Konture's internal parser suppresses the visibility checks for it.
        fileAnnotation("Suppress(*INVISIBLE_*)")
        // What a declaration may be is left to `PublicDeclarationSpec`, which reads the KDoc and the `.internal` line.
        allow(anythingElse)
    }


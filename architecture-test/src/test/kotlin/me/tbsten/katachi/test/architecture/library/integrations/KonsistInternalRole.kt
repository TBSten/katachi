package me.tbsten.katachi.test.architecture.library.integrations

import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

private const val KONSIST_MAIN_PACKAGE: String = "me/tbsten/katachi/konsist"

fun DeclarationContainerScope.konsistInternalModule() = "KonsistInternal".role {
    title = "Konsist 連携の内部 (katachi-konsist)"
    summary = "katachi-konsist の internal パッケージ。利用者には見えない実装なので、変更は katachiDiff で半分に数える"
    // Declarations in an internal package are not the module's surface.
    diffWeight = 0.5
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.Konsist)
    layout {
        "katachi-konsist" {
            mainSourceSet / kotlin / KONSIST_MAIN_PACKAGE / "internal" / "*".ktFile()
            mainSourceSet / kotlin / KONSIST_MAIN_PACKAGE / "declarations" / "internal" / "*".ktFile()
            mainSourceSet / kotlin / KONSIST_MAIN_PACKAGE / "katachi" / "internal" / "*".ktFile()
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
        // No layer comes after this one, and what of katachi it may reach is the build's opt-in (see `katachi-konsist/build.gradle.kts`).
        `import`("**")
        // A file reaching `:katachi`'s internals says so once at its top.
        fileAnnotation("OptIn")
        // What a declaration may be is left to `PublicDeclarationSpec`, which reads the KDoc and the `.internal` line.
        allow(anythingElse)
    }

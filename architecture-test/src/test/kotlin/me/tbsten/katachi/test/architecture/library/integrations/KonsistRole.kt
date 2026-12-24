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

private const val KONSIST_MAIN_PACKAGE: String = "me/tbsten/katachi/konsist"

fun DeclarationContainerScope.konsistModule() = "Konsist".role {
    title = "Konsist 連携 (katachi-konsist)"
    summary = "konsist { } を layout { } の中に書けるようにする。katachi の public な面だけに乗る"
    description = """
        `katachi-konsist/build.gradle.kts` で opt-in しているのは `@ExperimentalKatachiApi` だけです。
        IDE プラグインに判定の経緯を渡す `declarations/internal` の 2 ファイルだけが、`@file:OptIn(InternalKatachiApi::class)` で katachi の `dsl.internal` を使っています。
    """.trimIndent()
    example("Konsist.kt", "\"...\".konsist { } の入口")
    example("KonsistScope.kt", "Konsist の問い合わせ語彙 + must / mustNot / mustBeEmpty")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.Konsist)
    layout {
        "katachi-konsist" {
            mainSourceSet / kotlin / KONSIST_MAIN_PACKAGE / "*".ktFile()
            // `ktFileContent { }`: the same kind of file, Kotlin sources of this backend, so the same
            // four rules hold for them rather than a role of their own.
            mainSourceSet / kotlin / KONSIST_MAIN_PACKAGE / "declarations" / "*".ktFile()
            // `katachiDefinition()`: the group that keeps a project's own definition files in the recommended shape.
            mainSourceSet / kotlin / KONSIST_MAIN_PACKAGE / "katachi" / "*".ktFile()
        }
        // KATACHI-570: the prototype of an engine that may take Konsist's place. Its files get roles of their own when it is
        // adopted; until then nothing below these is checked, and a change there counts for this role.
        "katachi-kotlin" / "src".ignore()
        "katachi-kotlin-engine" / "src".ignore()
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


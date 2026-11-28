package me.tbsten.katachi.test.architecture.library.core.internal.processor

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.laterLayerImportsOf
import me.tbsten.katachi.test.architecture.KATACHI_MAIN_PACKAGE

fun DeclarationContainerScope.definitionJson() = "DefinitionJson".role {
    title = "definition.json の形"
    summary = "IDE プラグインが読む definition.json の形と、それを組み立てる処理"
    example("DefinitionJsonBuilder.kt", "走査とテンプレートから definition.json の形を組み立てる")
    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "ide" / "internal" / "DefinitionJson*".ktFile()
        }
    }
    packageAndLayerImports()
}

private const val LAYER: String = "ide"

// Written here rather than in a shared file: katachi captures the first frame outside itself as
// the declaration site of a `konsist { }`, of a `ktFileContent { }` and of each line in it, so a
// shared wrapper would make every layer role report the same line.
@OptIn(ExperimentalKatachiApi::class)
private fun RoleScope.packageAndLayerImports() =
    ktFileContent {
        `package`(matchingDirectory)
        `import`("**")
        laterLayerImportsOf(LAYER).forEach { not.`import`(it) }
        // What a declaration may be is left to `PublicDeclarationSpec`, which reads the KDoc and the `.internal` line.
        allow(anythingElse)
    }


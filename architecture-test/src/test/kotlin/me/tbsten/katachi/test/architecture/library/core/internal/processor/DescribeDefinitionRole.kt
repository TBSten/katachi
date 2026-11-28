package me.tbsten.katachi.test.architecture.library.core.internal.processor

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.konsist.LayerDependency
import me.tbsten.katachi.test.architecture.KATACHI_MAIN_PACKAGE

fun DeclarationContainerScope.describeDefinition() = "DescribeDefinition".role {
    title = "定義の書き出しの入口"
    summary = "IDE プラグインが走らせる、定義を definition.json に書き出す入口"
    example("DescribeDefinition.kt", "katachiInternalDefinitionJson の入口。IDE プラグインが走らせる")
    example("DeclarationExplanations.kt", "宣言の説明文を definition.json に載せる形に直す")
    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "ide" / "internal" / "DescribeDefinition".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "ide" / "internal" / "DeclarationExplanations".ktFile()
        }
    }
    packageAndLayerImports()
}

@OptIn(ExperimentalKatachiApi::class)
private fun RoleScope.packageAndLayerImports() =
    ktFileContent {
        `package`(matchingDirectory)
        LayerDependency.import()
        // What a declaration may be is left to `PublicDeclarationSpec`, which reads the KDoc and the `.internal` line.
        allow(anythingElse)
    }


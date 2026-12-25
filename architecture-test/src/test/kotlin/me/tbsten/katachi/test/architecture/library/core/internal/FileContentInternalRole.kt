package me.tbsten.katachi.test.architecture.library.core.internal

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.*
import me.tbsten.katachi.test.architecture.KATACHI_MAIN_PACKAGE
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents
import me.tbsten.katachi.test.architecture.konsist.LayerDependency

fun DeclarationContainerScope.fileContentInternal() = "FileContentInternal".role {
    title = "ファイルの中身の検査の実装"
    summary = "解析した木に中身の書き方を当てて違反を集める検査と、位置つきの木・パターン"
    example("ContentChecker.kt", "解析した木を中身の書き方に照らして違反を集める")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CoreDsl)
    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "filecontent" / "internal" / "*".ktFile()
        }
    }
    packageAndLayerImports()
}

private fun RoleScope.packageAndLayerImports() =
    ktFileContent {
        `package`(matchingDirectory)
        LayerDependency.import()
        // What a declaration may be is left to `PublicDeclarationSpec`, which reads the KDoc and the `.internal` line.
        allow(anythingElse)
    }

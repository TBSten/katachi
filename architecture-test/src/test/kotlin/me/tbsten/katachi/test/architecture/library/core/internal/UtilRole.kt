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

fun DeclarationContainerScope.util() = "Util".role {
    title = "内部の汎用ツール"
    summary = "ライブラリの中でだけ使う、標準ライブラリだけで書かれたツール"
    example("RunCatchingScoped.kt", "失敗を記録しながら最後まで進める runCatchingScoped")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CoreDsl, ScopeOfImpactComponent.CoreCheck)
    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "util" / "internal" / "*".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "internal" / "*".ktFile()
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


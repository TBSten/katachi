package me.tbsten.katachi.test.architecture.library.testing.architecturetest.architecturetest

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.testSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.ARCHITECTURE_TEST_PACKAGE
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.definitionEntryPoint() = "DefinitionEntryPoint".role {
    title = "定義のエントリーポイント"
    summary = "Gradle プラグインが生成するエントリーポイントの手書きの代わり。katachiDiff・katachiReviewLevel・katachiInternalDefinitionJson がクラス名で読み込む"
    example("ProjectArchitectureEntryPoint.kt", "定義と processor を katachiDiff・katachiReviewLevel・katachiInternalDefinitionJson に渡す object")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        "architecture-test" / testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "ProjectArchitectureEntryPoint".ktFile()
    }
    entryPointIsOneObject()
}

private fun RoleScope.entryPointIsOneObject() =
    "エントリーポイントは KatachiEntryPoint を実装する object 1つだけ".ktFileContent {
        `package`("me.tbsten.katachi.test.architecture")

        `import`("me.tbsten.katachi.**")

        required(`object`, fileName).superclass("KatachiEntryPoint") {
            allow(override, `val`, "*")
        }
    }

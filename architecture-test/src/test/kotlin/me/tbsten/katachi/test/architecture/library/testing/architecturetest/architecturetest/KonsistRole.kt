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

fun DeclarationContainerScope.konsist() = "Konsist".role {
    title = "Konsist の規則"
    summary = "層の role が konsist { } で使う、KDoc の例・internal パッケージ・命名の規則"
    example("KdocExamples.kt", "公開する宣言の KDoc に例が付いていることを確かめる規則")
    example("LayerDependency.kt", "層の順序（後ろの層を import しない）を Konsist で確かめる")
    example("InternalPackages.kt", "internal の宣言が internal パッケージにあることを確かめる規則")
    example("NamingConventions.kt", "名前の末尾（Impl・Scope）で決まる規約を確かめる規則")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        "architecture-test" / testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "konsist" {
            // None holds a wildcard, so all of them are required: a new shared file is a decision
            // written here, and moving one under a group's package is reported.
            "InternalPackages".ktFile()
            "KdocExamples".ktFile()
            "LayerDependency".ktFile()
            "NamingConventions".ktFile()
        }
    }
    supportHoldsConstantsAndFunctionsOnly()
}

private fun RoleScope.supportHoldsConstantsAndFunctionsOnly() =
    "共通部品は public な定数と関数だけを持ち、型を宣言しない".ktFileContent {
        `package`(matchingDirectory)

        `import`("com.lemonappdev.konsist.**")
        `import`("me.tbsten.katachi.ExperimentalKatachiApi")
        `import`("me.tbsten.katachi.konsist.declarations.KtFileContentScope")

        allow(const, `val`, "*")
        allow(`val`, "PUBLISHED_MODULES")
        allow(`fun`, "*")
        allow(`object`, "LayerDependency") {
            allow(`fun`, "*")
            allow(private, `val`, "*")
        }
        allow(private, anythingElse)
    }

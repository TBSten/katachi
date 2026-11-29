package me.tbsten.katachi.test.architecture.library.testing.architecturetest.architecturetest

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.konsist.katachi.katachiDefinition
import me.tbsten.katachi.test.architecture.ARCHITECTURE_TEST_ROOT_PACKAGE

// The one `*Spec.kt` of this module that is not a `Spec`: it runs the definition itself.
fun DeclarationContainerScope.katachiDefinitionSpec() =
    katachiDefinition.architectureTest(ARCHITECTURE_TEST_ROOT_PACKAGE, name = "KatachiDefinitionSpec", fileName = "ProjectArchitectureSpec") {
        title = "katachi 自身の定義のスペック"
        summary = "この定義でリポジトリ全体が宣言しきれていることを確かめるスペック"
        example("ProjectArchitectureSpec.kt", "この定義でリポジトリ全体が宣言しきれていることを確かめる")
    }

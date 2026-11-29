package me.tbsten.katachi.test.architecture.library.testing.architecturetest.architecturetest

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.konsist.katachi.katachiDefinition
import me.tbsten.katachi.test.architecture.ARCHITECTURE_TEST_ROOT_PACKAGE

// The layout and the rules of the entry are katachi-konsist's recommended ones: `val projectArchitecture`
// and nothing else, so no group or role is declared in it.
fun DeclarationContainerScope.katachiDefinition() =
    katachiDefinition.entry(ARCHITECTURE_TEST_ROOT_PACKAGE, name = "KatachiDefinition", diffWeight = null) {
        title = "katachi 自身の定義"
        summary = "architecture { } で group ごとの拡張関数を呼ぶだけの入口。定義はここから読み始める"
        example("ProjectArchitecture.kt", "定義の入口")
    }

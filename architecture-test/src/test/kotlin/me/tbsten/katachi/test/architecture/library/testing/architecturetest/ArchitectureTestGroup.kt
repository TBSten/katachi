package me.tbsten.katachi.test.architecture.library.testing.architecturetest

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.library.testing.architecturetest.architecturedefinition.architectureDefinitionGroup
import me.tbsten.katachi.test.architecture.library.testing.architecturetest.architecturetest.architectureTestGroup

fun DeclarationContainerScope.architectureTestOuterGroup() = "ArchitectureTest".group {
    title = "アーキテクチャテスト"

    architectureTestGroup()
    architectureDefinitionGroup()
}

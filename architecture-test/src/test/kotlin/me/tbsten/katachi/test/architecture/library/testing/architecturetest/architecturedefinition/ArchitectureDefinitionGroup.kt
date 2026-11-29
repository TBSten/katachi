package me.tbsten.katachi.test.architecture.library.testing.architecturetest.architecturedefinition

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.architectureDefinitionGroup() = "ArchitectureDefinition".group {
    title = "アーキテクチャ定義の型"

    constants()
    groupDefinition()
    roleDefinition()
}

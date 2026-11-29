package me.tbsten.katachi.test.architecture.library.core.internal.processor

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.processorGroup() = "Processor".group {
    title = "プロセッサの内部"

    runtime()
    definitionJson()
    describeDefinition()
}

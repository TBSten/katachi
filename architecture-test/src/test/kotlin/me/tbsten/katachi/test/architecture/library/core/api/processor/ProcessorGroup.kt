package me.tbsten.katachi.test.architecture.library.core.api.processor

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.library.core.api.processor.buildinprocessors.buildInProcessors

fun DeclarationContainerScope.processorGroup() = "Processor".group {
    title = "プロセッサ"

    core()
    buildInProcessors()
}

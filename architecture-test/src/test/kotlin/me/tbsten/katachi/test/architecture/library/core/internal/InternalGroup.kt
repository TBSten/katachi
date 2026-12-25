package me.tbsten.katachi.test.architecture.library.core.internal

import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.library.core.internal.processor.processorGroup

fun DeclarationContainerScope.internalGroup() = "Internal".group {
    title = "内部の実装"

    // Declarations in an internal package are not the library's surface; katachiDiff counts a change to them as half.
    diffWeight = 0.5

    processorGroup()
    fileContentInternal()
    util()
}

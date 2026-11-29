package me.tbsten.katachi.konsist.katachi.internal

internal fun String.lowerFirst(): String = replaceFirstChar { it.lowercase() }

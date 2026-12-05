package me.tbsten.katachi.dsl.internal

internal fun oneLine(value: String): String = value.replace("\r", "\\r").replace("\n", "\\n")

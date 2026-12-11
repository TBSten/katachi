package me.tbsten.katachi.check.internal

import me.tbsten.katachi.check.*

// A newline in a label would break what agents grep for (`^\[`).
internal fun oneLine(value: String): String =
    value.lineSequence().firstOrNull()?.trim().orEmpty().ifEmpty { "<empty>" }

// Stack trace deliberately omitted: it points into katachi, not the project.
internal fun causeLine(cause: Throwable): String {
    val type = cause::class.qualifiedName ?: cause::class.java.name
    val message = cause.message?.lineSequence()?.firstOrNull()?.trim()
    return if (message.isNullOrEmpty()) type else "$type: $message"
}

// Stack trace deliberately omitted: it points into katachi, not the project.
internal fun causeLines(cause: Throwable): List<String> {
    val rest = cause.message?.lines()?.drop(1).orEmpty()
        .map { it.trimEnd() }
        .filter { it.isNotEmpty() }
        .map { "$STEP$STEP$it" }
    return listOf("${STEP}Cause: ${causeLine(cause)}") + rest
}

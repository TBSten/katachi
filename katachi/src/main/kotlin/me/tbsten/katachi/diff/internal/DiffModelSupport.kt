package me.tbsten.katachi.diff.internal

import me.tbsten.katachi.check.internal.LayoutIndex
import me.tbsten.katachi.dsl.Role

// Whether a directory above the file is one `ignore()` leaves out, as the architecture test's walk skips it.
internal fun isUnderIgnored(index: LayoutIndex, path: String): Boolean {
    val segments = path.split('/')
    return (1 until segments.size).any { index.isIgnored(segments.take(it).joinToString("/")) }
}

// The most specific name wins: a role's own weight over its group's, a nested group's over its parent's.
// Null when no name on the way up has one, so the next source of weights gets its turn.
internal fun weightOf(role: Role, weights: Map<String, Double>): Double? {
    weights[role.qualifiedName]?.let { return it }
    for (depth in role.groupPath.size downTo 1) {
        weights[role.groupPath.take(depth).joinToString(".")]?.let { return it }
    }
    return null
}

internal const val ELLIPSIS: String = "…"

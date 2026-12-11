package me.tbsten.katachi.intellij.uitest.pbt.definition

import me.tbsten.katachi.intellij.testing.file

// How MatcherReference.kt fills a pattern's levels from a file's directory: wildcards, escapes and partial stars.

/** The pattern's levels with the file's directory filled in: `null` when a wildcard level has nothing to take. */
internal fun referenceInstantiate(pattern: List<String>, directory: List<String>): List<String>? {
    val filled = mutableListOf<String>()
    var next = 0
    for ((index, level) in pattern.withIndex()) {
        when {
            level == "**" -> {
                val start = minOf(next, directory.size)
                val after = pattern.size - index - 1
                val taken = maxOf(directory.size - start - after, 0)
                filled += directory.subList(start, start + taken)
                next += taken
            }

            hasUnescapedStar(level) -> {
                val taken = directory.getOrNull(next) ?: return null
                filled += if (referenceMatches(level, taken)) taken else fillStars(level, taken)
                next++
            }

            else -> {
                filled += unescape(level)
                next++
            }
        }
    }
    return filled
}

private fun hasUnescapedStar(level: String): Boolean {
    var index = 0
    while (index < level.length) {
        if (level[index] == '\\') {
            index += 2
            continue
        }
        if (level[index] == '*') return true
        index++
    }
    return false
}

private fun fillStars(level: String, value: String): String = buildString {
    var index = 0
    while (index < level.length) {
        when {
            level[index] == '\\' && index + 1 < level.length -> {
                append(level[index + 1])
                index += 2
            }
            level[index] == '*' -> {
                append(value)
                index++
            }
            else -> {
                append(level[index])
                index++
            }
        }
    }
}

private fun unescape(level: String): String = buildString {
    var index = 0
    while (index < level.length) {
        if (level[index] == '\\' && index + 1 < level.length) {
            append(level[index + 1])
            index += 2
        } else {
            append(level[index])
            index++
        }
    }
}

package me.tbsten.katachi.docs.internal

internal fun splitCells(row: String): List<String> {
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var index = 0
    val trimmed = row.trim()
    while (index < trimmed.length) {
        val char = trimmed[index]
        when {
            char == '\\' && index + 1 < trimmed.length && trimmed[index + 1] == '|' -> {
                current.append('|')
                index++
            }

            char == '`' -> {
                val ticks = trimmed.drop(index).takeWhile { it == '`' }.length
                val close = trimmed.indexOf("`".repeat(ticks), index + ticks)
                val end = if (close < 0) index + ticks else close + ticks
                current.append(trimmed.substring(index, end).replace("\\|", "|"))
                index = end - 1
            }

            char == '|' -> {
                cells += current.toString().trim()
                current.clear()
            }

            else -> current.append(char)
        }
        index++
    }
    cells += current.toString().trim()
    if (trimmed.startsWith("|")) cells.removeAt(0)
    if (trimmed.endsWith("|") && !trimmed.endsWith("\\|") && cells.isNotEmpty()) cells.removeAt(cells.lastIndex)
    return cells
}

internal fun String.removeLeadingSpaces(count: Int): String = drop(takeWhile { it == ' ' }.length.coerceAtMost(count))

internal fun indentOf(line: String): Int = line.takeWhile { it == ' ' }.length

internal val FENCE: Regex = Regex("^( {0,3})(`{3,}|~{3,})[ \t]*([^\\s`]*)")

internal val HEADING: Regex = Regex("^ {0,3}(#{1,6})[ \t]+(.+?)[ \t]*#*[ \t]*$")

internal val RULE: Regex = Regex("^ {0,3}([-*_])([ \t]*\\1){2,}[ \t]*$")

internal val QUOTE: Regex = Regex("^ {0,3}> ?")

internal val LIST_ITEM: Regex = Regex("^( *)([-*+]|\\d{1,9}[.)])[ \t]+(.*)$")

internal val TABLE_SEPARATOR: Regex = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*$")

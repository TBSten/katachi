package me.tbsten.katachi.docs.internal

// The blocks the pages are written with: headings, paragraphs, lists, tables, code blocks, quotes
// and rules. Headings take the ids the docs site would give them, so `#slug` links hold.
internal class HtmlBlocks(
    private val lines: List<String>,
    private val slugger: HeadingSlugger?,
) {
    private val out = StringBuilder()

    fun render(): String {
        var index = 0
        while (index < lines.size) {
            index = renderBlockAt(index)
        }
        return out.toString()
    }

    private fun renderBlockAt(index: Int): Int {
        val line = lines[index]
        return when {
            line.isBlank() -> index + 1
            FENCE.containsMatchIn(line) -> renderCode(index)
            HEADING.matches(line) -> renderHeading(index)
            RULE.matches(line) -> {
                out.append("<hr>\n")
                index + 1
            }

            isTableAt(index) -> renderTable(index)
            QUOTE.containsMatchIn(line) -> renderQuote(index)
            LIST_ITEM.matches(line) -> renderList(index, out)
            else -> renderParagraph(index)
        }
    }

    private fun renderCode(start: Int): Int {
        val open = FENCE.find(lines[start])!!
        val marker = open.groupValues[2]
        val indent = open.groupValues[1].length
        val language = open.groupValues[3]
        var index = start + 1
        val code = mutableListOf<String>()
        while (index < lines.size) {
            val trimmed = lines[index].trim()
            if (trimmed.length >= marker.length && trimmed.all { it == marker[0] }) {
                index++
                break
            }
            code += lines[index].removeLeadingSpaces(indent)
            index++
        }
        out.append("<pre><code")
        if (language.isNotEmpty()) out.append(" class=\"language-").append(escapeHtml(language)).append('"')
        out.append('>').append(escapeHtml(code.joinToString("\n"))).append("</code></pre>\n")
        return index
    }

    private fun renderHeading(index: Int): Int {
        val match = HEADING.matchEntire(lines[index])!!
        val level = match.groupValues[1].length
        val title = match.groupValues[2]
        out.append("<h").append(level)
        slugger?.let { out.append(" id=\"").append(escapeHtml(it.next(title))).append('"') }
        out.append('>').append(inlineHtml(title)).append("</h").append(level).append(">\n")
        return index + 1
    }

    private fun isTableAt(index: Int): Boolean =
        '|' in lines[index] && index + 1 < lines.size && TABLE_SEPARATOR.matches(lines[index + 1]) && '-' in lines[index + 1]

    private fun renderTable(start: Int): Int {
        out.append("<table>\n<thead>\n").append(tableRowHtml(lines[start], "th")).append("</thead>\n<tbody>\n")
        var index = start + 2
        while (index < lines.size && lines[index].isNotBlank() && '|' in lines[index]) {
            out.append(tableRowHtml(lines[index], "td"))
            index++
        }
        out.append("</tbody>\n</table>\n")
        return index
    }

    private fun tableRowHtml(line: String, cell: String): String =
        splitCells(line).joinToString(separator = "", prefix = "<tr>", postfix = "</tr>\n") {
            "<$cell>${inlineHtml(it)}</$cell>"
        }

    private fun renderQuote(start: Int): Int {
        var index = start
        val inner = mutableListOf<String>()
        while (index < lines.size && QUOTE.containsMatchIn(lines[index])) {
            inner += lines[index].replaceFirst(QUOTE, "")
            index++
        }
        out.append("<blockquote>\n").append(HtmlBlocks(inner, slugger = null).render()).append("</blockquote>\n")
        return index
    }

    private fun renderParagraph(start: Int): Int {
        var index = start
        val text = mutableListOf<String>()
        while (index < lines.size && (index == start || !startsBlock(index))) {
            text += lines[index].trim()
            index++
        }
        out.append("<p>").append(inlineHtml(text.joinToString("\n"))).append("</p>\n")
        return index
    }

    private fun startsBlock(index: Int): Boolean {
        val line = lines[index]
        return line.isBlank() || FENCE.containsMatchIn(line) || HEADING.matches(line) || RULE.matches(line) ||
            QUOTE.containsMatchIn(line) || LIST_ITEM.matches(line) || isTableAt(index)
    }

    // An item's own lines, then the items nested under it by a deeper indent.
    private fun renderList(start: Int, target: StringBuilder): Int {
        val first = LIST_ITEM.matchEntire(lines[start])!!
        val baseIndent = first.groupValues[1].length
        val ordered = first.groupValues[2][0].isDigit()
        val tag = if (ordered) "ol" else "ul"
        val number = first.groupValues[2].takeWhile { it.isDigit() }.toIntOrNull()
        target.append("<").append(tag)
        if (ordered && number != null && number != 1) target.append(" start=\"").append(number).append('"')
        target.append(">\n")
        var index = start
        while (index < lines.size) {
            val item = LIST_ITEM.matchEntire(lines[index])
            if (item == null || item.groupValues[1].length != baseIndent || item.groupValues[2][0].isDigit() != ordered) break
            val text = StringBuilder(item.groupValues[3])
            val nested = StringBuilder()
            index++
            while (index < lines.size) {
                val line = lines[index]
                val child = LIST_ITEM.matchEntire(line)
                when {
                    line.isBlank() -> {
                        val next = nextListItemAfterBlank(index, baseIndent)
                        if (next != null) index = next
                        break
                    }

                    child != null && child.groupValues[1].length > baseIndent -> index = renderList(index, nested)
                    child == null && nested.isEmpty() && indentOf(line) > baseIndent && !startsBlock(index) ->
                        text.append('\n').append(line.trim()).also { index++ }

                    else -> break
                }
            }
            target.append("<li>").append(inlineHtml(text.toString()))
            if (nested.isNotEmpty()) target.append('\n').append(nested)
            target.append("</li>\n")
        }
        target.append("</").append(tag).append(">\n")
        return index
    }

    private fun nextListItemAfterBlank(blank: Int, baseIndent: Int): Int? {
        val next = (blank + 1 until lines.size).firstOrNull { lines[it].isNotBlank() } ?: return null
        val item = LIST_ITEM.matchEntire(lines[next]) ?: return null
        return next.takeIf { item.groupValues[1].length >= baseIndent }
    }
}

private fun splitCells(row: String): List<String> {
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

private fun String.removeLeadingSpaces(count: Int): String = drop(takeWhile { it == ' ' }.length.coerceAtMost(count))

private fun indentOf(line: String): Int = line.takeWhile { it == ' ' }.length

private val FENCE: Regex = Regex("^( {0,3})(`{3,}|~{3,})[ \t]*([^\\s`]*)")

private val HEADING: Regex = Regex("^ {0,3}(#{1,6})[ \t]+(.+?)[ \t]*#*[ \t]*$")

private val RULE: Regex = Regex("^ {0,3}([-*_])([ \t]*\\1){2,}[ \t]*$")

private val QUOTE: Regex = Regex("^ {0,3}> ?")

private val LIST_ITEM: Regex = Regex("^( *)([-*+]|\\d{1,9}[.)])[ \t]+(.*)$")

private val TABLE_SEPARATOR: Regex = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*$")

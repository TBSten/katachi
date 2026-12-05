package me.tbsten.katachi.docs.internal

internal fun escapeHtml(text: String): String = buildString(text.length) {
    for (char in text) {
        when (char) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            else -> append(char)
        }
    }
}

// Only what the pages are written with: code spans, links, `**`, `*` and `_`. Anything else is
// text, and no raw HTML passes through, so a description cannot put markup into the page.
internal fun inlineHtml(markdown: String): String = buildString {
    var index = 0
    while (index < markdown.length) {
        index = appendInlineAt(markdown, index)
    }
}

private fun StringBuilder.appendInlineAt(text: String, index: Int): Int {
    val char = text[index]
    return when {
        char == '\\' && index + 1 < text.length && text[index + 1] in ESCAPABLE -> {
            append(escapeHtml(text[index + 1].toString()))
            index + 2
        }

        char == '`' -> appendCodeSpan(text, index)
        char == '[' -> appendLink(text, index)
        text.startsWith("**", index) -> appendEmphasis(text, index, "**", "strong")
        char == '*' || (char == '_' && startsWord(text, index)) ->
            appendEmphasis(text, index, char.toString(), "em")

        else -> {
            append(escapeHtml(char.toString()))
            index + 1
        }
    }
}

private fun StringBuilder.appendCodeSpan(text: String, index: Int): Int {
    val ticks = text.drop(index).takeWhile { it == '`' }.length
    val fence = "`".repeat(ticks)
    val close = closingFence(text, index + ticks, ticks)
    if (close < 0) {
        append(fence)
        return index + ticks
    }
    val code = text.substring(index + ticks, close)
    val trimmed = if (code.length > 1 && code.startsWith(' ') && code.endsWith(' ') && code.isNotBlank()) {
        code.substring(1, code.length - 1)
    } else {
        code
    }
    append("<code>").append(escapeHtml(trimmed)).append("</code>")
    return close + ticks
}

private fun closingFence(text: String, from: Int, ticks: Int): Int {
    var position = from
    while (position < text.length) {
        if (text[position] != '`') {
            position++
            continue
        }
        val run = text.drop(position).takeWhile { it == '`' }.length
        if (run == ticks) return position
        position += run
    }
    return -1
}

private fun StringBuilder.appendEmphasis(text: String, index: Int, mark: String, tag: String): Int {
    val start = index + mark.length
    val close = text.indexOf(mark, start)
    val usable = close > start && !text[start].isWhitespace() && !text[close - 1].isWhitespace()
    if (!usable) {
        append(escapeHtml(mark))
        return start
    }
    append("<$tag>").append(inlineHtml(text.substring(start, close))).append("</$tag>")
    return close + mark.length
}

private fun startsWord(text: String, index: Int): Boolean =
    index == 0 || !text[index - 1].isLetterOrDigit()

private fun StringBuilder.appendLink(text: String, index: Int): Int {
    val textEnd = matchingBracket(text, index)
    if (textEnd < 0 || textEnd + 1 >= text.length || text[textEnd + 1] != '(') {
        append('[')
        return index + 1
    }
    val targetEnd = matchingParenthesis(text, textEnd + 1)
    if (targetEnd < 0) {
        append('[')
        return index + 1
    }
    val label = inlineHtml(text.substring(index + 1, textEnd))
    val href = hrefOf(text.substring(textEnd + 2, targetEnd).trim())
    if (href == null) append(label) else append("<a href=\"").append(escapeHtml(href)).append("\">").append(label).append("</a>")
    return targetEnd + 1
}

private fun matchingBracket(text: String, open: Int): Int {
    var depth = 0
    var position = open
    while (position < text.length) {
        when (text[position]) {
            '\\' -> position++
            '`' -> {
                val ticks = text.drop(position).takeWhile { it == '`' }.length
                val close = closingFence(text, position + ticks, ticks)
                position = if (close < 0) position + ticks - 1 else close + ticks - 1
            }

            '[' -> depth++
            ']' -> if (--depth == 0) return position
        }
        position++
    }
    return -1
}

private fun matchingParenthesis(text: String, open: Int): Int {
    var depth = 0
    for (position in open until text.length) {
        when (text[position]) {
            '(' -> depth++
            ')' -> if (--depth == 0) return position
            ' ', '\n' -> return -1
        }
    }
    return -1
}

// A page links to the pages of its own format: `.md` becomes `.html`, and a scheme the page has
// no reason to open (`javascript:`) leaves the text without a link.
private fun hrefOf(target: String): String? {
    val scheme = SCHEME.find(target)?.value?.dropLast(1)?.lowercase()
    if (scheme != null) return target.takeIf { scheme in SAFE_SCHEMES }
    val path = target.substringBefore('#')
    if (target.startsWith("#") || target.startsWith("/") || !path.endsWith(PAGE_EXTENSION)) return target
    return path.removeSuffix(PAGE_EXTENSION) + HTML_EXTENSION + target.removePrefix(path)
}

private val SCHEME: Regex = Regex("^[A-Za-z][A-Za-z0-9+.\\-]*:")

private val SAFE_SCHEMES: Set<String> = setOf("http", "https", "mailto")

private const val ESCAPABLE: String = "\\`*_{}[]()#+-.!|<>~"

internal const val HTML_EXTENSION: String = ".html"

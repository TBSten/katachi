package me.tbsten.katachi.script.internal

/** `sed 's://.*::'`: everything from the first `//`. */
internal fun List<String>.naiveStripped(): List<String> = map(::stripLineCommentNaive)

internal fun unquote(s: String) = s.replace(Regex("^[\\s\"']+|[\\s\"']+$"), "")

internal fun normAlias(alias: String) = alias.replace('_', '.').replace('-', '.')

/** The index after the string literal that opens at [start]. A line end closes it too, so a quote cut by a comment never swallows the rest. */
internal fun skipString(text: String, start: Int): Int {
    val quote = text[start]
    var i = start + 1
    while (i < text.length && text[i] != quote && text[i] != '\n') i += if (text[i] == '\\') 2 else 1
    return (i + 1).coerceAtMost(text.length)
}

/** The index of the `)` that closes the `(` at [open], strings skipped; the end of [text] when it is not closed. */
internal fun closingParenthesis(text: String, open: Int): Int {
    var depth = 0
    var i = open
    while (i < text.length) {
        when (text[i]) {
            '"', '\'' -> {
                i = skipString(text, i)
                continue
            }
            '(' -> depth++
            ')' -> if (--depth == 0) return i
        }
        i++
    }
    return text.length
}

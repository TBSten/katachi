@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.json.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentNode
import me.tbsten.katachi.filecontent.internal.ContentScalar
import me.tbsten.katachi.filecontent.internal.ContentScalarKind

// The scalars of JSON: strings with their escapes, numbers, and the words `true`, `false` and `null`.

internal fun JsonCursor.readString(): String {
    advance()
    val out = StringBuilder()
    while (true) {
        if (atEnd) fail("A string is not closed")
        val c = peek()
        when {
            c == '"' -> {
                advance()
                return out.toString()
            }
            c == '\\' -> {
                advance()
                if (atEnd) fail("A string is not closed")
                out.append(readEscape())
            }
            c < ' ' -> fail("A control character must be escaped inside a string")
            else -> {
                out.append(c)
                advance()
            }
        }
    }
}

private fun JsonCursor.readEscape(): Char {
    val c = peek()
    advance()
    return when (c) {
        '"' -> '"'
        '\\' -> '\\'
        '/' -> '/'
        'b' -> '\b'
        'f' -> '\u000C'
        'n' -> '\n'
        'r' -> '\r'
        't' -> '\t'
        'u' -> {
            if (!hasAtLeast(4)) fail("A \\u escape needs 4 hex digits")
            val hex = take(4)
            val code = hex.toIntOrNull(16) ?: fail("A \\u escape needs 4 hex digits, got '$hex'")
            advance(4)
            code.toChar()
        }
        else -> fail("Unknown escape '\\$c'")
    }
}

internal fun JsonCursor.readNumber(): ContentNode {
    val at = here()
    val start = pos
    if (peek() == '-') advance()
    when {
        peek() == '0' -> advance()
        peek() in '1'..'9' -> digits()
        else -> fail("A digit was expected in the number")
    }
    if (peek() == '.') {
        advance()
        if (peek() !in '0'..'9') fail("A digit was expected after '.'")
        digits()
    }
    if (peek() == 'e' || peek() == 'E') {
        advance()
        if (peek() == '+' || peek() == '-') advance()
        if (peek() !in '0'..'9') fail("A digit was expected in the exponent")
        digits()
    }
    return ContentScalar(at, ContentScalarKind.Number, slice(start))
}

private fun JsonCursor.digits() {
    while (peek() in '0'..'9') advance()
}

internal fun JsonCursor.readLiteral(word: String, kind: ContentScalarKind): ContentNode {
    val at = here()
    if (!startsWith(word)) fail("Unexpected '${peek()}', a value was expected")
    advance(word.length)
    return ContentScalar(at, kind, word)
}

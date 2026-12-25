@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.json.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentLocation

/** The text being read, the position in it (1-based line and column), and the failure that points at it. */
internal class JsonCursor(private val text: String) {
    var pos: Int = 0
        private set
    private var line: Int = 1
    private var column: Int = 1

    val atEnd: Boolean get() = pos >= text.length

    fun peek(): Char = if (pos < text.length) text[pos] else '\u0000'

    fun here(): ContentLocation = ContentLocation(line, column)

    fun startsWith(word: String): Boolean = text.startsWith(word, pos)

    fun slice(from: Int): String = text.substring(from, pos)

    fun take(count: Int): String = text.substring(pos, pos + count)

    fun hasAtLeast(count: Int): Boolean = pos + count <= text.length

    fun advance(count: Int = 1) {
        repeat(count) {
            if (text[pos] == '\n') {
                line++
                column = 1
            } else {
                column++
            }
            pos++
        }
    }

    fun skipWhitespace() {
        while (!atEnd && (peek() == ' ' || peek() == '\t' || peek() == '\n' || peek() == '\r')) advance()
    }

    fun fail(message: String): Nothing = throw JsonSyntaxError(message, here())
}

internal class JsonSyntaxError(message: String, val location: ContentLocation) : RuntimeException(message)

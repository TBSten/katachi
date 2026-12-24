package me.tbsten.katachi.kotlin.engine.analysisapi.internal

internal class LineIndex(text: String) {
    private val starts: IntArray = buildList {
        add(0)
        for ((index, char) in text.withIndex()) if (char == '\n') add(index + 1)
    }.toIntArray()

    fun lineOf(offset: Int): Int {
        val found = starts.binarySearch(offset)
        return if (found >= 0) found + 1 else -found - 1
    }
}

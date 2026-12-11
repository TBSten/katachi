package me.tbsten.katachi.dsl.internal

import me.tbsten.katachi.dsl.KatachiGlobSyntaxException

// Star and DoubleStar are the only tokens whose matched text is handed back as a value.
internal sealed interface GlobToken {
    val start: Int
    val end: Int

    class Literal(val character: Char, override val start: Int, override val end: Int) : GlobToken

    class Star(val capturing: Boolean, override val start: Int, override val end: Int) : GlobToken

    class DoubleStar(override val start: Int, override val end: Int) : GlobToken

    class Question(override val start: Int, override val end: Int) : GlobToken

    class CharClass(
        val negated: Boolean,
        val members: List<GlobClassMember>,
        override val start: Int,
        override val end: Int,
    ) : GlobToken

    class Alternation(
        val alternatives: List<List<GlobToken>>,
        override val start: Int,
        override val end: Int,
    ) : GlobToken

    class Separator(override val start: Int, override val end: Int) : GlobToken
}

internal sealed interface GlobClassMember {
    class Single(val character: Char) : GlobClassMember
    class Range(val from: Char, val to: Char) : GlobClassMember
}

// Lenient reads never throw: an unclosed `{` or `[` runs to the end of the text, and an escape that escapes
// nothing is kept as written.
internal object GlobLexer {
    private const val MAX_EXPANSION: Int = 64

    fun scan(text: String, separator: Char): List<GlobToken> = GlobScanner(text, separator, strict = true).run()

    fun scanLeniently(text: String, separator: Char? = null): List<GlobToken> =
        GlobScanner(text, separator, strict = false).run()

    fun capturingStarCount(segment: String): Int =
        scanLeniently(segment).count { it is GlobToken.Star && it.capturing }

    fun hasGlobWildcard(text: String): Boolean = scanLeniently(text).any { it.isWildcard() }

    fun hasNonCapturingWildcard(text: String): Boolean =
        scanLeniently(text).any { it is GlobToken.Question || it is GlobToken.CharClass || it is GlobToken.Alternation }

    fun replaceCapturingStars(segment: String, replacement: (index: Int) -> String?): String {
        val result = StringBuilder()
        var copiedUntil = 0
        var index = 0
        for (token in scanLeniently(segment)) {
            if (token !is GlobToken.Star || !token.capturing) continue
            val replaced = replacement(index++) ?: continue
            result.append(segment, copiedUntil, token.start).append(replaced)
            copiedUntil = token.end
        }
        return result.append(segment, copiedUntil, segment.length).toString()
    }

    // null when expansion would produce more than 64 strings.
    fun expandBraces(pattern: String): List<String>? {
        var results = listOf("")
        var copiedUntil = 0
        for (token in scanLeniently(pattern)) {
            if (token !is GlobToken.Alternation) continue
            val literal = pattern.substring(copiedUntil, token.start)
            val alternatives = token.alternatives.map { alternative ->
                if (alternative.isEmpty()) "" else pattern.substring(alternative.first().start, alternative.last().end)
            }
            if (results.size.toLong() * alternatives.size > MAX_EXPANSION) return null
            results = results.flatMap { prefix -> alternatives.map { prefix + literal + it } }
            copiedUntil = token.end
        }
        val tail = pattern.substring(copiedUntil)
        return results.map { it + tail }
    }

    fun unescapeLiteral(text: String): String {
        val result = StringBuilder()
        var index = 0
        while (index < text.length) {
            if (text[index] == '\\' && index + 1 < text.length) index++
            result.append(text[index])
            index++
        }
        return result.toString()
    }

    private fun GlobToken.isWildcard(): Boolean = this !is GlobToken.Literal && this !is GlobToken.Separator
}

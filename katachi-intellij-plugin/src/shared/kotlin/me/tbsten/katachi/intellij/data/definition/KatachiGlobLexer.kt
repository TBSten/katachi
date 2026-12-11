package me.tbsten.katachi.intellij.data.definition

// Port of katachi's `GlobLexer`; `glob-cases.json` pins the two together.
// Reads leniently: only `KatachiGlob.compile` is strict.
internal object KatachiGlobLexer {
    private const val MAX_EXPANSION: Int = 64

    fun scan(text: String, separator: Char): List<KatachiGlobToken> = KatachiGlobScanner(text, separator, strict = true).run()

    fun scanLeniently(text: String, separator: Char? = null): List<KatachiGlobToken> =
        KatachiGlobScanner(text, separator, strict = false).run()

    fun capturingStarCount(segment: String): Int =
        scanLeniently(segment).count { it is KatachiGlobToken.Star && it.capturing }

    fun hasGlobWildcard(text: String): Boolean = scanLeniently(text).any { it.isWildcard() }

    fun hasNonCapturingWildcard(text: String): Boolean =
        scanLeniently(text).any { it is KatachiGlobToken.Question || it is KatachiGlobToken.CharClass || it is KatachiGlobToken.Alternation }

    fun replaceCapturingStars(segment: String, replacement: (index: Int) -> String?): String {
        val result = StringBuilder()
        var copiedUntil = 0
        var index = 0
        for (token in scanLeniently(segment)) {
            if (token !is KatachiGlobToken.Star || !token.capturing) continue
            val replaced = replacement(index++) ?: continue
            result.append(segment, copiedUntil, token.start).append(replaced)
            copiedUntil = token.end
        }
        return result.append(segment, copiedUntil, segment.length).toString()
    }

    fun expandBraces(pattern: String): List<String>? {
        var results = listOf("")
        var copiedUntil = 0
        for (token in scanLeniently(pattern)) {
            if (token !is KatachiGlobToken.Alternation) continue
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

    private fun KatachiGlobToken.isWildcard(): Boolean = this !is KatachiGlobToken.Literal && this !is KatachiGlobToken.Separator
}

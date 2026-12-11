package me.tbsten.katachi.dsl.internal

// How Glob.compile turns a pattern's tokens into its regex, one segment at a time.

internal fun splitIntoSegments(tokens: List<GlobToken>): List<List<GlobToken>> {
    val segments = mutableListOf<List<GlobToken>>()
    var current = mutableListOf<GlobToken>()
    for (token in tokens) {
        if (token is GlobToken.Separator) {
            segments += current
            current = mutableListOf()
        } else {
            current += token
        }
    }
    segments += current
    return segments
}

private const val REGEX_METACHARACTERS: String = "\\.[]{}()*+-?^$|&/<>"

internal fun literalPrefixOf(segments: List<List<GlobToken>>): List<String> {
    val prefix = mutableListOf<String>()
    for (segment in segments) {
        if (!segment.all { it is GlobToken.Literal }) break
        prefix += segment.joinToString("") { (it as GlobToken.Literal).character.toString() }
    }
    return prefix
}

internal fun escapeForRegex(character: Char): String =
    if (character in REGEX_METACHARACTERS) "\\$character" else character.toString()

// kinds gets one entry per capturing `*`, so the n-th regex group is the n-th entry.
internal fun tokensExpression(
    tokens: List<GlobToken>,
    escapedSeparator: String,
    kinds: MutableList<GlobGroupKind>,
): String {
    val expression = StringBuilder()
    for (token in tokens) {
        when (token) {
            is GlobToken.Literal -> expression.append(escapeForRegex(token.character))
            is GlobToken.Star -> if (token.capturing) {
                // Zero characters or more, never crossing a separator.
                expression.append("([^$escapedSeparator]*)")
                kinds += GlobGroupKind.Single
            } else {
                expression.append("[^$escapedSeparator]*")
            }
            is GlobToken.Question -> expression.append("[^$escapedSeparator]")
            is GlobToken.CharClass -> expression.append(classExpression(token, escapedSeparator))
            is GlobToken.Alternation -> expression.append(
                token.alternatives.joinToString("|", prefix = "(?:", postfix = ")") {
                    tokensExpression(it, escapedSeparator, kinds)
                },
            )
            // The scanner keeps these out of a segment's tokens (and a `**` is handled by the caller).
            is GlobToken.DoubleStar, is GlobToken.Separator -> Unit
        }
    }
    return expression.toString()
}

private fun classExpression(token: GlobToken.CharClass, escapedSeparator: String): String {
    val members = token.members.joinToString("") { member ->
        when (member) {
            is GlobClassMember.Single -> escapeForRegex(member.character)
            is GlobClassMember.Range -> "${escapeForRegex(member.from)}-${escapeForRegex(member.to)}"
        }
    }
    return when {
        token.negated -> "[^$members$escapedSeparator]"
        // A range can run across the separator's code point, which must still not match.
        token.members.any { it is GlobClassMember.Range } -> "[$members&&[^$escapedSeparator]]"
        else -> "[$members]"
    }
}

// The regex of the whole pattern; kinds and groupSegments get one entry per regex group, in order.
internal fun segmentsExpression(
    segmentTokens: List<List<GlobToken>>,
    leadingSeparator: Boolean,
    separator: Char,
    kinds: MutableList<GlobGroupKind>,
    groupSegments: MutableList<Int>,
): String {
    val escapedSeparator = escapeForRegex(separator)
    val oneLevel = "[^$escapedSeparator]+"
    val manyLevels = "($oneLevel(?:$escapedSeparator$oneLevel)*)"
    val expression = StringBuilder()
    if (leadingSeparator) expression.append(escapedSeparator)

    segmentTokens.forEachIndexed { index, level ->
        val groupsBefore = kinds.size
        // A preceding `**` has already emitted the separator that follows it, inside
        // its own optional group, so that `a/**/b` still matches `a/b`.
        val needsSeparator = index > 0 && segmentTokens[index - 1].singleOrNull() !is GlobToken.DoubleStar
        if (level.singleOrNull() is GlobToken.DoubleStar) {
            kinds += GlobGroupKind.Recursive
            if (index == segmentTokens.lastIndex) {
                expression.append(
                    if (needsSeparator) "(?:$escapedSeparator$manyLevels)?" else "$manyLevels?",
                )
            } else {
                if (needsSeparator) expression.append(escapedSeparator)
                expression.append("(?:$manyLevels$escapedSeparator)?")
            }
        } else {
            if (needsSeparator) expression.append(escapedSeparator)
            expression.append(tokensExpression(level, escapedSeparator, kinds))
        }
        repeat(kinds.size - groupsBefore) { groupSegments += index }
    }
    return expression.toString()
}

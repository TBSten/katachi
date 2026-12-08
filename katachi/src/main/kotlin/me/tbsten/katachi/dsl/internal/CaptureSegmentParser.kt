package me.tbsten.katachi.dsl.internal

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.KatachiAdjacentCaptureException
import me.tbsten.katachi.dsl.KatachiCaptureInsideBracketsException
import me.tbsten.katachi.dsl.KatachiUnknownCaptureTransformException

// Adjacent tokens, or a token beside a literal `*`, would fuse into `**` (any depth), so they are rejected.
internal fun parseCaptureSegment(segment: String, declaredAt: DeclarationSite): CaptureSegment? {
    if (!segment.containsCaptureToken()) return null
    val parts = mutableListOf<SegmentPart>()
    val literal = StringBuilder()
    var index = 0
    while (index < segment.length) {
        val character = segment[index]
        if (character == CAPTURE_TOKEN_START) {
            if (literal.isNotEmpty()) {
                parts += SegmentPart.Literal(literal.toString())
                literal.clear()
            }
            val end = segment.indexOf(CAPTURE_TOKEN_END, index + 1)
            val inner = segment.substring(index + 1, end)
            val name = inner.substringBefore(TRANSFORM_SEPARATOR)
            val spelling = inner.substringAfter(TRANSFORM_SEPARATOR, missingDelimiterValue = "")
            val transform = if (spelling.isEmpty()) {
                null
            } else {
                CaptureTransform.fromSpelling(spelling)
                    ?: throw KatachiUnknownCaptureTransformException(name = name, spelling = spelling)
            }
            parts += SegmentPart.Capture(name, transform)
            index = end + 1
        } else {
            literal.append(character)
            index++
        }
    }
    if (literal.isNotEmpty()) parts += SegmentPart.Literal(literal.toString())
    val result = CaptureSegment(parts)
    requireNoCapturesInsideBrackets(result, declaredAt)
    requireNoAdjacentCaptures(result, declaredAt)
    return result
}

// A `*` inside `{...}` or `[...]` is never handed back as a value, so a name there could not be read.
private fun requireNoCapturesInsideBrackets(segment: CaptureSegment, declaredAt: DeclarationSite) {
    val tokens = GlobLexer.scanLeniently(segment.globSegment)
    var offset = 0
    for (part in segment.parts) {
        when (part) {
            is SegmentPart.Literal -> offset += part.text.length
            is SegmentPart.Capture -> {
                val enclosing = tokens.firstOrNull {
                    (it is GlobToken.Alternation || it is GlobToken.CharClass) && offset >= it.start && offset < it.end
                }
                if (enclosing != null) {
                    throw KatachiCaptureInsideBracketsException(
                        key = segment.display(),
                        name = part.name,
                        opening = if (enclosing is GlobToken.Alternation) '{' else '[',
                        declaredAt = declaredAt,
                    )
                }
                offset++
            }
        }
    }
}

// A lone token covering a whole level is fine; abutting wildcards are not.
private fun requireNoAdjacentCaptures(segment: CaptureSegment, declaredAt: DeclarationSite) {
    // A token touches whatever character sits right against it: the last character of a
    // literal before it, or the first character of a literal after it.
    fun touchesFromBefore(part: SegmentPart?): Boolean =
        part is SegmentPart.Capture || (part is SegmentPart.Literal && part.text.endsWith('*'))
    fun touchesFromAfter(part: SegmentPart?): Boolean =
        part is SegmentPart.Capture || (part is SegmentPart.Literal && part.text.startsWith('*'))

    segment.parts.forEachIndexed { index, part ->
        if (part !is SegmentPart.Capture) return@forEachIndexed
        val before = segment.parts.getOrNull(index - 1)
        val after = segment.parts.getOrNull(index + 1)
        if (!touchesFromBefore(before) && !touchesFromAfter(after)) return@forEachIndexed
        val names = buildList {
            if (before is SegmentPart.Capture) add(before.name)
            add(part.name)
            if (after is SegmentPart.Capture) add(after.name)
        }.distinct()
        throw KatachiAdjacentCaptureException(key = segment.display(), names = names, declaredAt = declaredAt)
    }
}

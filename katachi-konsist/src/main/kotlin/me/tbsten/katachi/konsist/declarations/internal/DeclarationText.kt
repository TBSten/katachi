package me.tbsten.katachi.konsist.declarations.internal

import com.lemonappdev.konsist.api.provider.KoAnnotationProvider
import com.lemonappdev.konsist.api.provider.KoContextParametersProvider
import com.lemonappdev.konsist.api.provider.KoTextProvider

internal fun <T> contextParametersOf(declaration: T): List<ParameterFact>
    where T : KoContextParametersProvider, T : KoTextProvider, T : KoAnnotationProvider =
    declaration.contextParameters
        .map { ParameterFact(it.name, typeTextOf(it.type.text)) }
        .ifEmpty { contextReceiversOf(declaration.text, declaration.annotations.map { it.text }) }

// Konsist's `contextParameters` leaves out a context receiver (`context(Logger)`), so those are read off the text, each named `_`.
private fun contextReceiversOf(text: String, annotationTexts: List<String>): List<ParameterFact> {
    if (!CONTEXT_START.containsMatchIn(text)) return emptyList()
    val header = headerTextOf(codeOnly(text), annotationTexts.map(::codeOnly))
    val keyword = DECLARATION_KEYWORD.find(header)?.range?.first ?: header.length
    val open = CONTEXT_START.find(header)?.range?.takeIf { it.first < keyword }?.last ?: return emptyList()
    val close = closingParenthesisOf(header, open) ?: return emptyList()
    return splitAtTopLevelCommas(header.substring(open + 1, close))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { ParameterFact("_", typeTextOf(it)) }
}

private val CONTEXT_START = Regex("""\bcontext\s*\(""")

private val DECLARATION_KEYWORD = Regex("""\b(?:fun|val|var)\b""")

private fun closingParenthesisOf(code: String, open: Int): Int? {
    var depth = 0
    for (index in open until code.length) {
        when (code[index]) {
            '(' -> depth++
            ')' -> {
                depth--
                if (depth == 0) return index
            }
        }
    }
    return null
}

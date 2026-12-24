package me.tbsten.katachi.filecontent.internal

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.KatachiGlobSyntaxException
import me.tbsten.katachi.dsl.NamePattern
import me.tbsten.katachi.filecontent.KatachiContentPatternException

// The glob of a layout key and of a ktFileContent name, with no levels: a key or a value has no separator of its own.
internal class KeyPattern private constructor(private val pattern: NamePattern) {
    val source: String get() = pattern.pattern

    // Whether it names exactly the text it writes, which decides how a report words it.
    val isLiteral: Boolean = source.none { it in GLOB_CHARACTERS }

    fun matches(text: String): Boolean = pattern.matches(text)

    override fun toString(): String = source

    companion object {
        fun parse(source: String, declaredAt: DeclarationSite): KeyPattern = try {
            KeyPattern(NamePattern.compile(source))
        } catch (failure: KatachiGlobSyntaxException) {
            throw KatachiContentPatternException(source, declaredAt, failure)
        }
    }
}

private const val GLOB_CHARACTERS: String = "*?[]{}\\"

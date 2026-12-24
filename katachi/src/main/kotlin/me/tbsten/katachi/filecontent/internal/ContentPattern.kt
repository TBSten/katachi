package me.tbsten.katachi.filecontent.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite

/**
 * A name or value pattern of a content block, in the glob of a layout key and of a
 * `ktFileContent { }` name: `*` is any run of characters, `?` one character, `[abc]` one of a list,
 * `{a,b}` one of a few alternatives, and `\` makes the next character literal.
 *
 * It is what a format module uses for the names and values its own block vocabulary takes, so that
 * every format reads patterns the same way.
 *
 * ## Example 1: match an element name
 * ```kt
 * val pattern = ContentPattern.parse("{activity,service}", DeclarationSite.capture())
 * pattern.matches("service") // true
 * ```
 *
 * @property source the pattern as written.
 */
@InternalKatachiApi
public class ContentPattern private constructor(private val pattern: KeyPattern) {
    /** The pattern as written. */
    public val source: String get() = pattern.source

    /** Whether the whole of [text] matches the pattern. */
    public fun matches(text: String): Boolean = pattern.matches(text)

    override fun toString(): String = pattern.toString()

    /**
     * Where a pattern is read from its source.
     *
     * ## Example 1: read a pattern
     * ```kt
     * val pattern = ContentPattern.parse("*.xml", DeclarationSite.capture())
     * ```
     */
    public companion object {
        /**
         * Reads [source] as a pattern.
         *
         * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when [source] is not a pattern katachi reads.
         */
        public fun parse(source: String, declaredAt: DeclarationSite): ContentPattern =
            ContentPattern(KeyPattern.parse(source, declaredAt))
    }
}

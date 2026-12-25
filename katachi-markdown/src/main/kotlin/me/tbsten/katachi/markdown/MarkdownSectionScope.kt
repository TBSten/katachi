package me.tbsten.katachi.markdown

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.KatachiDsl

/**
 * The headings a Markdown file, or one section of it, may hold.
 *
 * ## Deny by default
 * A heading no line allows is rejected. [anythingInside] is the way out, for a section whose
 * headings are not the concern of the block.
 *
 * ## A heading is a level and a text
 * The level is the number of `#` (`#` is 1, `##` is 2), from 1 to 6; another level is refused where
 * the line is declared. The text is a pattern, the glob of a layout key and of a
 * `ktFileContent { }` name: `*` is any run of characters, `?` one character, `[abc]` one of a list
 * and `{a,b}` one of a few alternatives (write `\[` for a heading that holds a bracket). A line
 * holds any number of the headings it matches, and the first line that matches a heading is the
 * one that describes it.
 *
 * ## A section
 * A section is a heading and the headings of a deeper level under it, up to the next heading of
 * the same or a shallower level. The block of a line says what its section may hold; with no block
 * the section is not checked. A level may be skipped: a `###` right under a `#` is in the section
 * of the `#`.
 *
 * ## Example 1: a README with an Install section
 * ```kt
 * markdownFileContent {
 *     requiredHeading(1) {
 *         requiredHeading(2, "Install")
 *         allowHeading(2, "{Usage,License}")
 *     }
 * }
 * ```
 *
 * ## Example 2: sections nested three levels deep
 * ```kt
 * markdownFileContent {
 *     requiredHeading(1, "Changelog") {
 *         allowHeading(2, "v*.*.*") {
 *             allowHeading(3, "{Added,Changed,Fixed,Removed}") { }   // nothing deeper
 *         }
 *     }
 * }
 * ```
 *
 * ## Example 3: what each line reports
 * ```kt
 * // README.md
 * // 1: # katachi
 * // 2:
 * // 3: ## Usage
 * // 4:
 * // 5: ## Contributing
 * //
 * // with the block of Example 1:
 * // README.md:5 /# katachi/## Contributing: Not allowed: the heading "## Contributing"
 * // README.md:1 /# katachi: Missing: the heading level 2 "Install"
 * ```
 */
@KatachiDsl
@ExperimentalKatachiApi
public sealed interface MarkdownSectionScope {
    /**
     * Lets a heading of [level] whose text matches [text] be here, with what [block] describes under it.
     *
     * With no [block] the headings under it are not checked. An empty block `{ }` is a heading with
     * no deeper heading under it.
     *
     * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when [text] is not a pattern katachi reads.
     * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when [level] is not 1 to 6.
     */
    public fun allowHeading(level: Int, text: String = "*", block: MarkdownSectionScope.() -> Unit = { anythingInside() })

    /**
     * Asks for a heading of [level] whose text matches [text], with what [block] describes under it.
     *
     * A section without one is reported at the line of the heading the section starts with, or at
     * line 1 for the file itself.
     *
     * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when [text] is not a pattern katachi reads.
     * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when [level] is not 1 to 6.
     */
    public fun requiredHeading(level: Int, text: String = "*", block: MarkdownSectionScope.() -> Unit = { anythingInside() })

    /** Leaves the headings under this place unchecked. */
    public fun anythingInside()
}

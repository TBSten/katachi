package me.tbsten.katachi.markdown

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.KatachiDsl
import me.tbsten.katachi.filecontent.FileContentScope

/**
 * What a Markdown file may hold: the front matter, the headings (see [MarkdownSectionScope]) and the links.
 *
 * ## Front matter
 * Denied unless `frontMatter { }` is written. Its block is the vocabulary of `yamlFileContent { }`,
 * since the front matter is YAML, and is deny by default like it: write `anythingElse()` to let
 * the other keys be.
 *
 * Only the YAML form between two `---` lines is front matter. A TOML block between `+++` lines (as
 * Hugo writes it) is not recognized, and is read as part of the body.
 *
 * ## Headings
 * The lines of [MarkdownSectionScope], written directly in the block, are the headings the file
 * may hold outside any section: usually the one `#` title.
 *
 * ## Links
 * Checked only when `allowLink()` is written, and then a link whose destination no `allowLink`
 * matches is rejected. A destination is a pattern over what the file writes: `https:*`, `*.md`.
 * An inline link, a link in angle brackets, the destination of a reference definition and the
 * destination of an image are checked. A bare URL in the text is not a link.
 *
 * ## Example 1: a docs page with a title in its front matter
 * ```kt
 * markdownFileContent {
 *     frontMatter(required = true) {
 *         required("title") { string() }
 *     }
 *     allowHeading(2)
 *     allowLink("https:*")
 *     allowLink("mailto:*")
 * }
 * ```
 *
 * ## Example 2: front matter with known keys only, and any heading
 * ```kt
 * markdownFileContent {
 *     frontMatter {
 *         required("title") { string() }
 *         allow("tags") { array { items { string() } } }
 *         allow("draft") { boolean() }
 *     }
 *     anythingInside()
 * }
 * ```
 *
 * ## Example 3: what the front matter and the links report
 * ```kt
 * // docs/page.md
 * // 1: ---
 * // 2: title: 3
 * // 3: ---
 * // 4: See [the site](http://example.com).
 * //
 * // with the block of Example 1:
 * // docs/page.md:2 front matter $.title: Expected: a string / Found: a number 3
 * // docs/page.md:4 link http://example.com: Not allowed: the link to http://example.com (Allowed link destinations: https:*, mailto:*)
 * ```
 */
@KatachiDsl
@ExperimentalKatachiApi
public sealed interface MarkdownFileContentScope : MarkdownSectionScope {
    /**
     * Allows (or, with [required], asks for) the front matter, the YAML between the `---` lines at the
     * top of the file, with what [block] says it may hold.
     *
     * A violation inside it carries the line of the file, not of the front matter. A file with no
     * front matter is fine unless [required] is `true`.
     *
     * ## Example 1: front matter is optional, and holds a title when it is there
     * ```kt
     * frontMatter { required("title") { string() } }
     * ```
     *
     * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when the block already has a `frontMatter { }`.
     */
    public fun frontMatter(required: Boolean = false, block: FileContentScope.() -> Unit)

    /**
     * Lets a link whose destination matches [destination] be in the file, and turns the check of links on.
     *
     * Several lines mean "one of these". With no `allowLink` line at all, no link is looked at.
     *
     * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when [destination] is not a pattern katachi reads.
     */
    public fun allowLink(destination: String = "*")
}

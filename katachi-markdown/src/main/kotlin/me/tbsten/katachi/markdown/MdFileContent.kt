package me.tbsten.katachi.markdown

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.markdown.internal.declareMarkdownContent

/**
 * [markdownFileContent] under the name of the file extension: `md`.
 *
 * ## The same block, not a second kind
 * It reads the same files (`.md` and `.markdown`) and takes the same lines. The report still
 * prints `markdownFileContent`, and a role that writes both an unnamed `mdFileContent { }` and an
 * unnamed `markdownFileContent { }` declares the same constraint twice, which is refused.
 *
 * ## Which one to write
 * Either; pick one for a definition and keep to it. `mdFileContent` reads next to
 * `"README".mdFile()`, and `markdownFileContent` next to `"README".markdownFile()`.
 *
 * ## Example 1: a README that starts with a title
 * ```kt
 * "Readme".role {
 *     layout { "README".mdFile() }
 *     mdFileContent {
 *         requiredHeading(1) { allowHeading(2, "*") }
 *     }
 * }
 * ```
 *
 * ## Example 2: a changelog with one section per version
 * ```kt
 * "Changelog".role {
 *     layout { "CHANGELOG".mdFile() }
 *     mdFileContent {
 *         requiredHeading(1, "Changelog") {
 *             allowHeading(2, "v*.*.*") { allowHeading(3, "{Added,Changed,Fixed,Removed}") }
 *         }
 *     }
 * }
 * ```
 *
 * @param block the lines, written in [MarkdownFileContentScope].
 * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when a text or a destination is not a pattern katachi reads.
 * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when a line is written in a way that means
 *   nothing: a heading level outside 1 to 6, or a second `frontMatter { }` in one block.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException when the role it is
 *   written on declares no `layout { }`, so nothing could ever be covered.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun mdFileContent(block: MarkdownFileContentScope.() -> Unit) {
    declareMarkdownContent(fileConstraintScope, null, block, DeclarationSite.capture())
}

/**
 * The named [markdownFileContent][String.markdownFileContent] under the name of the file extension: `md`.
 *
 * ## The name
 * `this` is a sentence about the shape, as for the long name. The report prints it as
 * `<name> (markdownFileContent)`, whichever of the two spellings declared it.
 *
 * ## Example 1: name the shape of a page
 * ```kt
 * "Page".role {
 *     layout { "docs" / "*".mdFile() }
 *     "the shape of a docs page".mdFileContent {
 *         requiredHeading(1)
 *     }
 * }
 * ```
 *
 * ## Example 2: a named rule next to the unnamed block
 * ```kt
 * "Page".role {
 *     layout { "docs" / "*".mdFile() }
 *     mdFileContent { requiredHeading(1) }
 *     "a page links to https only".mdFileContent {
 *         anythingInside()
 *         allowLink("https:*")
 *     }
 * }
 * ```
 *
 * @param block the lines, written in [MarkdownFileContentScope].
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintNameException when the name is blank or holds a line break.
 * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when a text or a destination is not a pattern katachi reads.
 * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when a line is written in a way that means
 *   nothing: a heading level outside 1 to 6, or a second `frontMatter { }` in one block.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun String.mdFileContent(block: MarkdownFileContentScope.() -> Unit) {
    declareMarkdownContent(fileConstraintScope, this, block, DeclarationSite.capture())
}

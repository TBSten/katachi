package me.tbsten.katachi.markdown

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.markdown.internal.declareMarkdownContent

/**
 * Declares what the role's Markdown files may hold: their front matter, their headings and their links.
 *
 * ## What the block says
 * - **Headings are deny by default.** An empty `markdownFileContent { }` rejects every heading.
 *   `allowHeading(level, text)` lets a heading be and `requiredHeading(level, text)` asks for it;
 *   its block says which deeper headings may be under it ([MarkdownSectionScope]).
 * - **Front matter is denied unless `frontMatter { }` is written.** Its block is the vocabulary of
 *   `yamlFileContent { }`, since the front matter is YAML.
 * - **Links are checked only when `allowLink()` is written**, and then a link or an image no line
 *   allows is rejected.
 * - **The text between the headings is not checked**: paragraphs, lists, code blocks and tables
 *   may be anything.
 *
 * ## How Markdown is read
 * - As CommonMark. A `#` heading and an underlined one are headings; a `#` inside a code block is not.
 * - A heading's text is what the file writes, so `# The **API**` is the text `The **API**`.
 * - The front matter is the block between a first line `---` and the next line `---` (or `...`).
 * - No file is invalid Markdown, so there is no syntax error to report. Front matter that is not
 *   valid YAML is a violation by itself.
 *
 * ## Which files it reads
 * The files it covers whose name ends in `.md` or `.markdown`; any other file is skipped, as
 * `ktFileContent { }` skips what is not `.kt`. Written on the role it covers every file of the
 * role, and written inside a directory of the layout only the files under that directory. A block
 * that covers files and reads none of them is reported instead of passing
 * ([me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException]).
 *
 * ## One unnamed block per role
 * A role holds one unnamed `markdownFileContent { }`, and [mdFileContent] is the same block under
 * a shorter name. To write several, name each: `"a page has a title".markdownFileContent { }`.
 * It is checked by `FileConstraintCheck()`.
 *
 * ## Example 1: a page that starts with a title and has an Install section
 * ```kt
 * "Page".role {
 *     layout { "docs" / "*".markdownFile() }
 *     markdownFileContent {
 *         frontMatter { required("title") { string() } }
 *         requiredHeading(1) {
 *             requiredHeading(2, "Install")
 *             allowHeading(2, "{Usage,License}")
 *         }
 *     }
 * }
 * ```
 *
 * ## Example 2: what a file that breaks it is reported as
 * ```kt
 * // docs/guide.md
 * // 1: ---
 * // 2: draft: true
 * // 3: ---
 * // 4: # Guide
 * // 5:
 * // 6: ## Setup
 * //
 * // docs/guide.md:2 front matter $.draft: Not allowed: key "draft" (Allowed here: title)
 * // docs/guide.md:2 front matter $: Missing: key "title"
 * // docs/guide.md:6 /# Guide/## Setup: Not allowed: the heading "## Setup"
 * // docs/guide.md:4 /# Guide: Missing: the heading level 2 "Install"
 * ```
 *
 * ## Example 3: only the links, for the pages of one directory
 * ```kt
 * "Page".role {
 *     layout {
 *         "docs" {
 *             "*".markdownFile()
 *             markdownFileContent {
 *                 anythingInside()        // any heading
 *                 frontMatter { anythingElse() }
 *                 allowLink("https:*")
 *                 allowLink("*.md")       // a page next to this one
 *             }
 *         }
 *         "README".markdownFile()         // not under docs/, so not checked by the block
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
 * @featured
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun markdownFileContent(block: MarkdownFileContentScope.() -> Unit) {
    declareMarkdownContent(fileConstraintScope, null, block, DeclarationSite.capture())
}

/**
 * [markdownFileContent] with a name for the block, printed in the report next to the role.
 *
 * ## The name
 * `this` is a sentence about the shape ("the shape of a docs page"), not an identifier. The
 * report prints it as `<name> (markdownFileContent)`. Everything else is as for the unnamed form.
 *
 * ## Several blocks on one role
 * A role holds one unnamed block and any number of named ones, each reported under its own name,
 * so a file that breaks one rule is told which.
 *
 * ## Example 1: name the shape of a page
 * ```kt
 * "Page".role {
 *     layout { "docs" / "*".markdownFile() }
 *     "the shape of a docs page".markdownFileContent {
 *         requiredHeading(1)
 *     }
 * }
 * ```
 *
 * ## Example 2: two rules, each reported under its own name
 * ```kt
 * "Page".role {
 *     layout { "docs" / "*".markdownFile() }
 *     "a page has a title in its front matter".markdownFileContent {
 *         frontMatter(required = true) { required("title") { string() }; anythingElse() }
 *         anythingInside()
 *     }
 *     "a page links to https only".markdownFileContent {
 *         frontMatter { anythingElse() }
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
public fun String.markdownFileContent(block: MarkdownFileContentScope.() -> Unit) {
    declareMarkdownContent(fileConstraintScope, this, block, DeclarationSite.capture())
}

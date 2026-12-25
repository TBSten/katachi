package me.tbsten.katachi.dsl.markdown

import me.tbsten.katachi.dsl.LayoutFile
import me.tbsten.katachi.dsl.LayoutScope

/**
 * Declares a file with `.md` appended: `"README".markdownFile()` is `README.md`.
 *
 * The same as `"README.md".file()`, and produces the same declaration. `this` may be a pattern, as
 * in any file name: `"*".markdownFile()` is every `.md` file of the directory. [mdFile] is the
 * same word under the name of the extension.
 *
 * ## What it does not do
 * It says where the file is, not what is in it. What a Markdown file may hold is written with
 * `markdownFileContent { }` of the `katachi-markdown` module. A file named `.markdown` is declared
 * with `"notes.markdown".file()`, and is read by that block too.
 *
 * ## Example 1: declare a README
 * ```kt
 * import me.tbsten.katachi.dsl.markdown.markdownFile
 *
 * "docs" / "README".markdownFile()
 * ```
 *
 * ## Example 2: every Markdown file of a directory
 * ```kt
 * "docs" / "*".markdownFile()   // docs/install.md, docs/usage.md, ...
 * ```
 *
 * ## Example 3: a role of Markdown files, and what they hold
 * ```kt
 * "Page".role {
 *     layout { "docs" / "*".markdownFile() }
 *     markdownFileContent { requiredHeading(1) }
 * }
 * ```
 */
context(layoutScope: LayoutScope)
public fun String.markdownFile(): LayoutFile {
    val name = this
    return with(layoutScope) { "$name.md".file() }
}

/**
 * [markdownFile] under the name of the file extension: `"README".mdFile()` is `README.md`.
 *
 * The two produce the same declaration; pick one for a definition and keep to it. It reads next
 * to `mdFileContent { }` the way [markdownFile] reads next to `markdownFileContent { }`.
 *
 * ## Example 1: declare a README
 * ```kt
 * import me.tbsten.katachi.dsl.markdown.mdFile
 *
 * "README".mdFile()
 * ```
 *
 * ## Example 2: a role of Markdown files, and what they hold
 * ```kt
 * "Page".role {
 *     layout { "docs" / "*".mdFile() }
 *     mdFileContent { requiredHeading(1) }
 * }
 * ```
 */
context(layoutScope: LayoutScope)
public fun String.mdFile(): LayoutFile {
    val name = this
    return with(layoutScope) { "$name.md".file() }
}

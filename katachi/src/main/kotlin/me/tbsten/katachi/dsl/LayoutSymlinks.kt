package me.tbsten.katachi.dsl

import me.tbsten.katachi.dsl.internal.SymlinkDeclaration
import me.tbsten.katachi.dsl.internal.captureDeclarationSite
import me.tbsten.katachi.dsl.internal.requireNoCaptureToken

/**
 * Declares a symbolic link: `"CLAUDE.md".symlink(to = "AGENTS.md")`.
 *
 * `this` is the link's own name, read as `file()` reads one: it may hold a `*`, and
 * [optional][LayoutFile.optional] and [metadata][LayoutFile.metadata] work on what is returned.
 *
 * ## What the check reports
 * A link that does not exist is a [MissingFile][me.tbsten.katachi.check.MissingFile], like any
 * declared file. When something else is at the path, a
 * [SymlinkMismatch][me.tbsten.katachi.check.SymlinkMismatch] says what:
 * - a plain file, or a directory: a copy somebody made in place of the link
 * - a link with nothing where it points
 * - a link that points somewhere other than [to]
 *
 * ## What it does not do
 * The check never follows a link, so nothing below one is checked. Declare the files where they
 * really are. `file()` accepts a link as well as a file; write that when either will do.
 *
 * ## Example 1: a link that keeps two names for one file
 * ```kt
 * import me.tbsten.katachi.dsl.symlink
 *
 * "AgentGuide".role {
 *     layout {
 *         "AGENTS.md".file()
 *         "CLAUDE.md".symlink(to = "AGENTS.md")
 *     }
 * }
 * ```
 *
 * ## Example 2: the target is written from the project root
 * ```kt
 * layout {
 *     // The link itself holds "../../skills/katachi".
 *     ".claude" / "skills" / "katachi".symlink(to = "skills/katachi")
 * }
 * ```
 *
 * ## Example 3: any link, wherever it points
 * ```kt
 * layout {
 *     ".claude" / "skills" / "*".symlink()
 * }
 * ```
 *
 * @param to where the link points, as a path from the project root, or an absolute path. It is
 *   compared as written, so a `*` in it is no wildcard, and only with the path the link itself
 *   holds: a link to another link is declared with the path of that other link. `null` accepts any
 *   target that exists.
 * @throws KatachiStrayCaptureTokenException when [to] holds a `capture("...")`.
 * @throws KatachiTemplateOnSymlinkException when a `.template { }` is attached to the link, noticed
 *   when the layout is flattened.
 * @see LayoutScope.file
 */
context(layoutScope: LayoutScope)
public fun String.symlink(to: String? = null): LayoutFile {
    to?.let { requireNoCaptureToken(it, where = "the target of a symlink()", declaredAt = captureDeclarationSite()) }
    val name = this
    val link = with(layoutScope) { name.file() }
    link.leaf.symlink = SymlinkDeclaration(to)
    return link
}

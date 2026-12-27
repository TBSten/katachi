package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException

/**
 * `.template { }` was attached to a path declared with `symlink()`.
 *
 * A template writes a plain file, and the check would report that file for not being a link.
 *
 * ## Example 1: catch a template on a symbolic link
 * ```kt
 * val thrown = shouldThrow<KatachiTemplateOnSymlinkException> {
 *     architecture {
 *         "docs".group {
 *             "AgentGuide".role {
 *                 layout { "CLAUDE.md".symlink(to = "AGENTS.md").template { "" } }
 *             }
 *         }
 *     }.validate(fakeFileSystem)
 * }
 * thrown.path shouldBe "CLAUDE.md"
 * ```
 *
 * @see LayoutFile.template
 * @see symlink
 */
@ExperimentalKatachiApi
public class KatachiTemplateOnSymlinkException internal constructor(
    /** The role whose declaration this is, qualified. */
    public val role: String,
    /** The declared path of the link, with every named level shown as `${capture("name")}`. */
    public val path: String,
    /** Where `.template { }` was written. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = """
        `.template { }` at $declaredAt is attached to "$path" of role "$role", which is declared with symlink().
        A template writes a plain file, and the check would report that file for not being a symbolic link.
        Attach the template to the file the link points to, or declare "$path" with file() if it should be a plain file.
    """.trimIndent(),
)

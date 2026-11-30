package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException

/**
 * `.template { }` was attached to a path that still holds an unnamed `*` / `**`, or a `?`, `[...]` or `{...}`.
 *
 * Generating a file needs a value for every level its path leaves open, and no `--arg` name
 * reaches an unnamed wildcard. Name every `*` with `capture("...")`.
 *
 * ## Example 1: catch a template on a path with an unnamed wildcard
 * ```kt
 * val thrown = shouldThrow<KatachiTemplateOnWildcardException> {
 *     architecture {
 *         "data".group {
 *             "Repository".role {
 *                 layout {
 *                     "repository" / "*Repository.kt".file()
 *                         .template { "" }
 *                 }
 *             }
 *         }
 *     }.validate(fakeFileSystem)
 * }
 * thrown.role shouldBe "data.Repository"
 * ```
 *
 * @see LayoutFile.template
 */
@ExperimentalKatachiApi
public class KatachiTemplateOnWildcardException internal constructor(
    /** The role whose declaration this is, qualified. */
    public val role: String,
    /** The declared path, with every named level shown as `${capture("name")}`. */
    public val path: String,
    /** Where `.template { }` was written. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            """`.template { }` at $declaredAt is attached to "$path" of role "$role", whose """ +
                "path still holds an unnamed wildcard.",
        )
        appendLine(
            "Generating a file needs a value for every level the path leaves open, and an " +
                "unnamed * or **, or a ?, [...] or {...}, has no --arg name for that value to arrive as.",
        )
        append(
            "Name every remaining * with capture(\"...\"), such as " +
                "\"\${capture(\"name\")}Repository.kt\".file(), and write ?, [...] and {...} out as " +
                "the name the file will have.",
        )
    },
)

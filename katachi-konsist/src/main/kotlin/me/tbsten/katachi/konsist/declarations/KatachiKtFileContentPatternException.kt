package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.KatachiGlobSyntaxException
import me.tbsten.katachi.konsist.declarations.internal.KtFileContentPatternRefusal

/**
 * A pattern of `ktFileContent { }` that katachi's glob cannot read, raised while the definition
 * is read.
 *
 * Every name, path and type is a pattern in the same glob `layout { }` reads: `*`, `**`, `?`,
 * `[abc]` and `{a,b}`. What is refused is one that cannot be read, such as an unclosed `{` or `[`,
 * an empty import level or a reversed range. In a type, `?` says nullable and is not a wildcard.
 *
 * ## Example 1: catch an import pattern with an empty level
 * ```kt
 * val error = shouldThrow<KatachiKtFileContentPatternException> {
 *     architecture {
 *         "Screen".role {
 *             layout { "*Screen".ktFile() }
 *             ktFileContent { `import`("androidx..compose") }
 *         }
 *     }
 * }
 * error.what shouldBe KtFileContentPatternKind.Import
 * ```
 */
@ExperimentalKatachiApi
public class KatachiKtFileContentPatternException internal constructor(
    /** The pattern as it was written. */
    public val pattern: String,
    /** Which part of the line the pattern was written for. */
    public val what: KtFileContentPatternKind,
    /** Where the pattern was written. */
    public val declaredAt: DeclarationSite,
    cause: KatachiGlobSyntaxException?,
    problem: KtFileContentPatternRefusal? = null,
) : KatachiDeclarationException(message = patternMessage(pattern, what, declaredAt, cause, problem), cause = cause)

private fun patternMessage(
    pattern: String,
    what: KtFileContentPatternKind,
    declaredAt: DeclarationSite,
    cause: KatachiGlobSyntaxException?,
    problem: KtFileContentPatternRefusal?,
): String = listOfNotNull(
    "The ${what.label} pattern \"$pattern\" in ktFileContent { } at $declaredAt cannot be read.",
    problem?.why ?: cause?.message?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() },
    problem?.how ?: "Escape a literal *, ?, [, ], {, }, , or \\ with \\.",
).joinToString("\n")

package me.tbsten.katachi.template

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException

/**
 * `--arg template=` was given a set of specifiers that cannot mean what a run needs: none at all,
 * one that is empty, or two that name the same template.
 *
 * Refused before anything is generated, rather than ignored or generated twice. A template set
 * must also be named alone.
 *
 * ## Example 1: catch a run given the same specifier twice
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.GenerateCodeFromTemplate
 * import me.tbsten.katachi.template.KatachiInvalidTemplateSpecifierException
 *
 * val thrown = shouldThrow<KatachiInvalidTemplateSpecifierException> {
 *     projectArchitecture.process(
 *         GenerateCodeFromTemplate,
 *         GenerateCodeFromTemplate.Args(template = listOf("UseCase", "UseCase")),
 *     ).getOrThrow()
 * }
 * thrown.problem shouldBe KatachiInvalidTemplateSpecifierException.Problem.Duplicate
 * ```
 *
 * @see GenerateCodeFromTemplate
 * @see DescribeTemplates
 */
@ExperimentalKatachiApi
public class KatachiInvalidTemplateSpecifierException internal constructor(
    /** What is wrong with [specifiers][KatachiInvalidTemplateSpecifierException.specifiers]. */
    public val problem: Problem,
    /** The specifiers `--arg template=` carried, exactly as split on `,`. */
    public val specifiers: List<String>,
) : KatachiDeclarationException(
    message = buildString {
        when (problem) {
            Problem.Empty -> {
                appendLine("--arg template= was given no specifier.")
                append("Pass at least one, such as --arg template=UseCase, or drop --arg template= " +
                    "entirely to list every template with katachiTemplates instead of generating.")
            }
            Problem.EmptyElement -> {
                appendLine("""--arg template=${specifiers.joinToString(",")} holds an empty element.""")
                append(
                    "A comma separates specifiers, so two commas in a row -- or one at either end " +
                        "-- leave an empty one between them. Remove it, or the extra comma.",
                )
            }
            Problem.Duplicate -> {
                appendLine(
                    """--arg template=${specifiers.joinToString(",")} names the same template more """ +
                        "than once.",
                )
                append(
                    "Whether spelled the same way twice or reached through two different " +
                        "specifiers, one template can be generated only once per run. Remove the " +
                        "repeat.",
                )
            }
            Problem.TemplateSetNotAlone -> {
                appendLine(
                    """--arg template=${specifiers.joinToString(",")} names a template set together """ +
                        "with another specifier.",
                )
                append(
                    "A template set already gathers the templates it generates, and its members take " +
                        "their values from the set's own block, so a run takes one set alone. " +
                        "Pass the set by itself, or list the templates you want without the set.",
                )
            }
        }
    },
) {
    /**
     * What is wrong with a set of specifiers.
     *
     * ## Example 1: tell an empty set from a set with an empty element
     * ```kt
     * when (thrown.problem) {
     *     KatachiInvalidTemplateSpecifierException.Problem.Empty -> "pass at least one"
     *     else -> "check the commas"
     * }
     * ```
     */
    public enum class Problem {
        /** `--arg template=` (or `Args(template = emptyList())`) named nothing at all. */
        Empty,

        /** Two commas in a row, or one at either end, left an empty specifier between them. */
        EmptyElement,

        /** The same template, reached by the same spelling twice or by two different ones. */
        Duplicate,

        /** A template set was named together with another specifier; a set is generated alone. */
        TemplateSetNotAlone,
    }
}

package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.dsl.internal.InvalidArgReason
import me.tbsten.katachi.dsl.internal.InvalidTemplateValue
import me.tbsten.katachi.dsl.internal.TemplateParameterType
import me.tbsten.katachi.dsl.internal.articleFor

/**
 * The run had no value for one or more parameters, and no default to fall back on.
 *
 * Every missing name is reported at once: the template runs to the end first, so that a
 * second run is not needed to learn about the second missing value.
 *
 * ## Example 1: declare a template whose run can be short of values
 * ```kt
 * val arch = architecture {
 *     "domain".group {
 *         "UseCase".role {
 *             layout {
 *                 "useCase" / "UseCase.kt".file()
 *                     .template {
 *                         val name by stringParameter()
 *                         "interface ${name}UseCase"
 *                     }
 *             }
 *         }
 *     }
 * }
 * // `katachiTemplate --arg template=UseCase` with no `--arg name=...` is refused with
 * // `Template of role "UseCase" declared at ProjectArchitecture.kt:6 was run without values
 * // for: name.`
 * arch.allRoles.single().name shouldBe "UseCase"
 * ```
 *
 * @see TemplateScope.stringParameter
 */
@ExperimentalKatachiApi
public class KatachiMissingTemplateParameterException internal constructor(
    /** The role whose template was run. */
    public val role: String,
    /** Every name the run was short of, sorted. */
    public val names: List<String>,
    internal val accepted: Map<String, String>,
    /** Where `.template { }` was written. */
    public val declaredAt: DeclarationSite,
    cause: Throwable?,
    /**
     * The captures the template read with `captureValue(...)` that the run gave no value either,
     * sorted.
     *
     * They are not in [names][KatachiMissingTemplateParameterException.names]: a capture is
     * not a parameter, and is reported on its own once every parameter has a value.
     */
    public val missingCaptures: List<String> = emptyList(),
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            """Template of role "$role" declared at $declaredAt was run without values for: """ +
                "${names.joinToString(", ")}.",
        )
        appendLine("A parameter declared with no default has to be given a value on every run.")
        append(
            """Pass them as --arg, on the command line or in processors { args("template") { } }: """ +
                argPlaceholders(names) + ".",
        )
        acceptedLine(names, accepted)?.let { append("\n").append(it) }
        if (missingCaptures.isNotEmpty()) {
            append("\n")
            append(
                "The run gave no value for capture ${missingCaptures.joinToString(", ")} either, which " +
                    "the layout names and the template reads: pass " +
                    missingCaptures.joinToString(" ") { "--arg $it=<$it>" } + " as well.",
            )
        }
    },
    cause = cause,
)

/**
 * A run passed a value that its parameter cannot read as the type it was declared with.
 *
 * Every such value is reported at once, together with any value the run was missing: the
 * template runs to the end first. A value that does not fit is refused rather than read
 * as `false`, `0` or the default -- a guess there would produce the wrong files without a word.
 *
 * ## Example 1: declare a template whose run can pass an unreadable value
 * ```kt
 * val arch = architecture {
 *     "data".group {
 *         "Repository".role {
 *             layout {
 *                 "repository" / "Repository.kt".file()
 *                     .template {
 *                         val name by stringParameter()
 *                         val withImpl by booleanParameter(default = true)
 *                         "interface ${name}Repository // withImpl=$withImpl"
 *                     }
 *             }
 *         }
 *     }
 * }
 * // `katachiTemplate --arg template=Repository --arg name=User --arg withImpl=yes` is
 * // refused with `withImpl="yes": withImpl is a booleanParameter() declared at ...
 * // Accepted values: true, false.`
 * arch.allRoles.single().name shouldBe "Repository"
 * ```
 *
 * @see TemplateScope.booleanParameter
 * @see TemplateScope.intParameter
 * @see TemplateScope.enumParameter
 */
@ExperimentalKatachiApi
public class KatachiInvalidTemplateParameterValueException internal constructor(
    /** The role whose template was run. */
    public val role: String,
    /** Every parameter whose value could not be read, in declaration order. */
    public val names: List<String>,
    internal val problems: List<InvalidTemplateValue>,
    /** Names the run was also short of, sorted. Empty when none were missing. */
    public val missing: List<String>,
    internal val missingAccepted: Map<String, String>,
    /** Where `.template { }` was written. */
    public val declaredAt: DeclarationSite,
    cause: Throwable?,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            """Template of role "$role" declared at $declaredAt was given values it cannot """ +
                "read: ${names.joinToString(", ")}.",
        )
        for (problem in problems) appendLine("  " + problemLine(problem))
        appendLine(
            "Each parameter is read as the type it was declared with, and a value that does not " +
                "fit is refused rather than guessed at.",
        )
        val first = problems.first()
        append(
            """Pass a value it accepts as --arg, on the command line or in processors """ +
                """{ args("template") { } }, e.g. --arg ${first.name}=""" +
                first.type.exampleValue(first.default) + ".",
        )
        if (missing.isNotEmpty()) {
            append(
                "\nThe run was also short of values for: ${missing.joinToString(", ")}. " +
                    "Pass ${argPlaceholders(missing)}.",
            )
            acceptedLine(missing, missingAccepted)?.let { append(" ").append(it) }
        }
    },
    cause = cause,
)

private fun argPlaceholders(names: List<String>): String =
    names.joinToString(" ") { "--arg $it=<value>" }

private fun acceptedLine(names: List<String>, accepted: Map<String, String>): String? {
    val parts = names.mapNotNull { name -> accepted[name]?.let { "$name takes $it" } }
    return if (parts.isEmpty()) null else parts.joinToString("; ", postfix = ".")
}

private fun problemLine(problem: InvalidTemplateValue): String {
    val type = problem.type
    val head = """${problem.name}="${problem.raw}": ${problem.name} is ${articleFor(type.declaredWith)} """ +
        type.declaredWith
    return when {
        problem.reason == InvalidArgReason.OutOfRange ->
            "$head declared at ${problem.parameterDeclaredAt}, and that number is outside " +
                "${Int.MIN_VALUE}..${Int.MAX_VALUE}."
        type is TemplateParameterType.EnumType<*> ->
            "$head of ${type.label} declared at ${problem.parameterDeclaredAt} and takes an entry " +
                "name spelled exactly as declared. Accepted values: " +
                type.acceptedValues.joinToString(", ", postfix = ".")
        type.acceptedValues.isNotEmpty() ->
            "$head declared at ${problem.parameterDeclaredAt}. Accepted values: " +
                type.acceptedValues.joinToString(", ", postfix = ".")
        // The same example as the closing "e.g." line, so one message shows one accepted value.
        else ->
            "$head declared at ${problem.parameterDeclaredAt} and takes " +
                "${type.acceptedDescription ?: "any value"}, such as " +
                "${type.exampleValue(problem.default)}."
    }
}

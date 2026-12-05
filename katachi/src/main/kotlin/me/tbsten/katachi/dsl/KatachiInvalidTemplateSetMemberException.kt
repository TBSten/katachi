package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException

/**
 * A `template("...")` of a template set names a template that cannot be used as a member.
 *
 * Raised when the definition is evaluated, because the specifiers are resolved against every
 * template the definition declares once all of them are known.
 *
 * ## Example 1: catch a member that names no template
 * ```kt
 * val thrown = shouldThrow<KatachiInvalidTemplateSetMemberException> {
 *     architecture {
 *         "feature".group {
 *             "NewFeature".templateSet { template("feature.Missing") }
 *         }
 *     }.assert()
 * }
 * thrown.problem shouldBe KatachiInvalidTemplateSetMemberException.Problem.Unknown
 * ```
 *
 * @see TemplateSetScope.template
 */
@ExperimentalKatachiApi
public class KatachiInvalidTemplateSetMemberException internal constructor(
    /** The set's specifier, such as `feature.NewFeature`. */
    public val templateSet: String,
    /** The specifier the member was written with. */
    public val member: String,
    /** Which way the member is wrong. */
    public val problem: Problem,
    /**
     * The templates the specifier could have meant.
     *
     * Those it matched when [problem][KatachiInvalidTemplateSetMemberException.problem] is [Problem.Ambiguous], every declared template when it is
     * [Problem.Unknown], and the one template both members name when it is [Problem.Duplicate].
     */
    public val candidates: List<String>,
    /** Where the `template(...)` was written. */
    public val declaredAt: DeclarationSite,
    /** For [Problem.Duplicate], where the earlier `template(...)` of the same template was written. */
    public val firstDeclaredAt: DeclarationSite? = null,
) : KatachiDeclarationException(
    message = buildString {
        when (problem) {
            Problem.Unknown -> {
                appendLine("""Template set "$templateSet" has a member "$member" at $declaredAt that names no template.""")
                appendLine("A member is written as `--arg template=` takes it, such as group.Role or group.Role.id, and cannot be another template set.")
                append(
                    if (candidates.isEmpty()) {
                        "The definition declares no template at all; add a .template { } to a role first."
                    } else {
                        "Use one of: ${candidates.joinToString(", ")}."
                    },
                )
            }
            Problem.Ambiguous -> {
                appendLine("""Template set "$templateSet" has a member "$member" at $declaredAt that names more than one template.""")
                appendLine("It matches ${candidates.joinToString(", ")}.")
                append("Write the specifier in full, such as template(\"${candidates.first()}\").")
            }
            Problem.Duplicate -> {
                val resolved = candidates.single()
                appendLine("""Template set "$templateSet" has a member "$member" at $declaredAt that names "$resolved", which the member at $firstDeclaredAt already lists.""")
                appendLine("One template can be generated only once per run, however it is spelled.")
                append("Remove the repeat, or pass the values you need through one template(\"$resolved\") { } block.")
            }
        }
    },
) {
    /**
     * What is wrong with a member.
     *
     * ## Example 1: branch on the problem
     * ```kt
     * when (thrown.problem) {
     *     KatachiInvalidTemplateSetMemberException.Problem.Unknown -> thrown.candidates
     *     else -> emptyList()
     * }
     * ```
     */
    public enum class Problem {
        /** The specifier matches no template. */
        Unknown,

        /** The specifier matches more than one template. */
        Ambiguous,

        /** The same template is listed twice in one set. */
        Duplicate,
    }
}

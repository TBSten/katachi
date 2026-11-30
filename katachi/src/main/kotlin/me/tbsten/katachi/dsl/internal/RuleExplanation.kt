package me.tbsten.katachi.dsl.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite

/**
 * One line of a `ktFileContent { }` block, as the report prints it and where it was written.
 *
 * ## Example 1: point at the line that allowed a declaration
 * ```kt
 * val rule = RuleExplanation(text = "class HealthService", declaredAt = DeclarationSite("ServiceRole.kt", 80))
 * println("${rule.text} at ${rule.declaredAt}")
 * ```
 *
 * @constructor Takes the line as printed and where it was written.
 */
@InternalKatachiApi
public class RuleExplanation(
    /** The line as the report's `Allowed here:` prints it, with this file's values filled in. */
    public val text: String,
    /** Where the line was written: a helper's own line when a helper wrote it. */
    public val declaredAt: DeclarationSite,
) {
    override fun toString(): String = "RuleExplanation($text, $declaredAt)"
}

/**
 * How a top-level declaration was decided.
 *
 * ## Example 1: count the declarations a check would reject
 * ```kt
 * file.declarations.count { !it.verdict.isAllowed }
 * ```
 *
 * @property isAllowed whether the check lets the declaration be.
 */
@InternalKatachiApi
public enum class DeclarationVerdict(public val isAllowed: Boolean) {
    /** An allowed line matches it in full. */
    Allowed(isAllowed = true),

    /** No line matches it, and an `allow(..., anythingElse)` lets it be. */
    AllowedByAnythingElse(isAllowed = true),

    /** A `not.` line matches it. */
    Prohibited(isAllowed = false),

    /** An allowed line matches its name, and not the rest of it. */
    Mismatched(isAllowed = false),

    /** No line matches it, not even by name, and no `allow(..., anythingElse)` lets it be. */
    Unexpected(isAllowed = false),
}

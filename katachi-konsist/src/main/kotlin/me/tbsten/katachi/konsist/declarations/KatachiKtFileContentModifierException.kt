package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.konsist.declarations.internal.DeclarationKindName
import me.tbsten.katachi.konsist.declarations.internal.ModifierName
import me.tbsten.katachi.konsist.declarations.internal.applicableKinds

/**
 * A line of `ktFileContent { }` whose modifiers no declaration can have, raised while the
 * definition is read.
 *
 * The block is evaluated once with stand-in values (`fileName` is `Sample`) as soon as
 * `ktFileContent { }` is called, so a line like `` allow(data, `interface`, fileName) `` fails there and
 * then, pointing at the line, rather than matching nothing in every file. The same check runs for
 * every file during the check, where a line only one file reaches (behind an `if`) is caught.
 *
 * ## Example 1: catch a modifier that the kind cannot carry
 * ```kt
 * val error = shouldThrow<KatachiKtFileContentModifierException> {
 *     architecture {
 *         "UiState".role {
 *             layout { "*UiState".ktFile() }
 *             ktFileContent { allow(data, `interface`, fileName) }
 *         }
 *     }
 * }
 * error.line shouldBe "data interface Sample"
 * error.problem shouldBe KtFileContentModifierProblem.NotApplicable
 * ```
 */
@ExperimentalKatachiApi
public class KatachiKtFileContentModifierException internal constructor(
    /** The line as katachi reads it, with the stand-in values filled in: `data interface Sample`. */
    public val line: String,
    /** What is wrong with the modifiers. */
    public val problem: KtFileContentModifierProblem,
    /**
     * The modifiers the problem is about, in the order Kotlin writes them: both of a conflicting
     * pair, or the one that cannot be where it is.
     */
    public val modifiers: List<String>,
    /** The kind the modifier cannot be on, or `null` when the problem is not about a kind. */
    public val kind: String?,
    /** Where the line was written. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(message = modifierMessage(line, problem, modifiers, kind, declaredAt))

private fun modifierMessage(
    line: String,
    problem: KtFileContentModifierProblem,
    modifiers: List<String>,
    kind: String?,
    declaredAt: DeclarationSite,
): String {
    val named = modifiers.joinToString(" and ")
    val (why, how) = when (problem) {
        KtFileContentModifierProblem.Conflicting ->
            "$named cannot be on one declaration together." to
                "Write allow(${modifiers.joinToString(" or ")}, ...) to accept either, or keep only one of them."

        KtFileContentModifierProblem.OnlyInClassBody -> if (kind == null) {
            "$named is only valid on a member of a class, and this line is written directly in the file." to
                "Move the line into the { } of a class line."
        } else {
            "$named on a $kind is only valid inside a class, and this line is written directly in the file." to
                "Move the line into the { } of a class line, or remove $named."
        }

        KtFileContentModifierProblem.NotApplicable -> {
            val kinds = applicableKindsOf(modifiers)
            "$named can be put on $kinds only, so no declaration has this shape." to
                "Remove $named, or use $kinds."
        }
    }
    return listOf("Line \"$line\" in ktFileContent { } at $declaredAt cannot match anything.", why, how)
        .joinToString("\n")
}

private fun applicableKindsOf(modifiers: List<String>): String {
    val modifier = ModifierName.entries.firstOrNull { it.keyword == modifiers.firstOrNull() } ?: return "nothing"
    val kinds = DeclarationKindName.entries.filter { it in modifier.applicableKinds() }.map { it.keyword }
    return when (kinds.size) {
        0 -> "nothing"
        1 -> kinds.single()
        else -> kinds.dropLast(1).joinToString(", ") + " or " + kinds.last()
    }
}

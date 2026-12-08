package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.allowWriter

/**
 * The overloads of [AnythingElseAllow] that come after its first ones, kept in a file of their own to stay short.
 *
 * They are written exactly as the others are: the `allow(...)` lines with more modifiers in front.
 *
 * ## Example 1: the same line, with more modifiers
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *     allow(public, final, `class`, fileName)
 * }
 * ```
 */
@ExperimentalKatachiApi
public sealed interface AnythingElseAllowPart2 {
    /**
     * Allows what no other line matches, whatever its kind and name, with [modifier1] to [modifier9] in front.
     *
     * @throws KatachiKtFileContentModifierException when the modifiers cannot be on one declaration, or not here.
     * @throws KatachiKtFileContentLineException when a value comes from another block, or when written after
     *   `not.`, where it names nothing in particular to prohibit.
     */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        modifier8: Modifiers,
        modifier9: Modifiers,
        anything: AnythingElse,
    ): Unit = allowWriter.anythingElse(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9),
        anything,
    )

    /**
     * Allows what no other line matches, whatever its kind and name, with [modifier1] to [modifier10] in front.
     *
     * @throws KatachiKtFileContentModifierException when the modifiers cannot be on one declaration, or not here.
     * @throws KatachiKtFileContentLineException when a value comes from another block, or when written after
     *   `not.`, where it names nothing in particular to prohibit.
     */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        modifier8: Modifiers,
        modifier9: Modifiers,
        modifier10: Modifiers,
        anything: AnythingElse,
    ): Unit = allowWriter.anythingElse(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9, modifier10),
        anything,
    )
}

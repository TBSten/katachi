package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.requiredWriter

/**
 * The overloads of [FunctionRequired] that come after its first ones, kept in a file of their own to stay short.
 *
 * They are written exactly as the others are: the `required(...)` lines with more modifiers in front.
 *
 * ## Example 1: the same line, with more modifiers
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *     required(public, final, `class`, fileName)
 * }
 * ```
 */
@ExperimentalKatachiApi
public sealed interface FunctionRequiredPart2 : FunctionRequiredPart3 {
    /**
     * Writes the required line for a function named [name], with [modifier1] to [modifier8] in front.
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        modifier8: Modifiers,
        kind: FunctionKind,
        name: String,
    ): FunctionLine = requiredWriter.function(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8),
        kind, name,
    )

    /**
     * Writes the required line for a function named [name], with [modifier1] to [modifier9] in front.
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        modifier8: Modifiers,
        modifier9: Modifiers,
        kind: FunctionKind,
        name: String,
    ): FunctionLine = requiredWriter.function(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9),
        kind, name,
    )

    /**
     * Writes the required line for a function named [name], with [modifier1] to [modifier10] in front.
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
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
        kind: FunctionKind,
        name: String,
    ): FunctionLine = requiredWriter.function(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9, modifier10),
        kind, name,
    )

    /**
     * Writes the required line for an extension function named [name] on a receiver matching [receiver], carrying no modifier (`public` and `final` aside).
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [receiver] or [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(emptyList(), kind, name, receiver)

    /**
     * Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] in front.
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [receiver] or [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
        modifier1: Modifiers,
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1), kind, name, receiver)

    /**
     * Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] and [modifier2] in front.
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [receiver] or [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1, modifier2), kind, name, receiver)

    /**
     * Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] to [modifier3] in front.
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [receiver] or [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1, modifier2, modifier3), kind, name, receiver)

    /**
     * Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] to [modifier4] in front.
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [receiver] or [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1, modifier2, modifier3, modifier4), kind, name, receiver)
}

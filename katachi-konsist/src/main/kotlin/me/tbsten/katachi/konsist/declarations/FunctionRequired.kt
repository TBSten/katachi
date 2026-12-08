package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.requiredWriter

/**
 * The `required(...)` lines for a function that has to be there, written as `allow(...)` is.
 *
 * A name that is not a pattern asks for that function; a pattern asks for at least one matching
 * function. For an extension, the receiver's type may be written between `` `fun` `` and the name;
 * a line without it asks nothing about the receiver. The parameters and the return type are chained
 * after it.
 *
 * ## Example 1: a composable named after the file, and previews that may be there
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *     `import`("androidx.compose.**")
 *
 *     required(annotated("Composable"), public, `fun`, fileName)
 *     allow(annotated("Preview"), private, `fun`, "*Preview")
 * }
 * ```
 *
 * ## Example 2: an extension function of the scope the file defines
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *
 *     required(public, `fun`, "DeclarationContainerScope", "*")()  // public fun DeclarationContainerScope.xxx()
 * }
 * ```
 */
@ExperimentalKatachiApi
public sealed interface FunctionRequired : FunctionRequiredPart2 {
    /**
     * Writes the required line for a function named [name], carrying no modifier (`public` and `final` aside).
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
        kind: FunctionKind,
        name: String,
    ): FunctionLine = requiredWriter.function(emptyList(), kind, name)

    /**
     * Writes the required line for a function named [name], with [modifier1] in front.
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
        modifier1: Modifiers,
        kind: FunctionKind,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1), kind, name)

    /**
     * Writes the required line for a function named [name], with [modifier1] and [modifier2] in front.
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        kind: FunctionKind,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1, modifier2), kind, name)

    /**
     * Writes the required line for a function named [name], with [modifier1] to [modifier3] in front.
     *
     * @throws KatachiKtFileContentModifierException when no declaration can have the modifiers here.
     * @throws KatachiKtFileContentPatternException when [name] is not a pattern katachi reads.
     * @throws KatachiKtFileContentLineException when a value comes from another block.
     */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        kind: FunctionKind,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1, modifier2, modifier3), kind, name)

    /**
     * Writes the required line for a function named [name], with [modifier1] to [modifier4] in front.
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
        kind: FunctionKind,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1, modifier2, modifier3, modifier4), kind, name)

    /**
     * Writes the required line for a function named [name], with [modifier1] to [modifier5] in front.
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
        kind: FunctionKind,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1, modifier2, modifier3, modifier4, modifier5), kind, name)

    /**
     * Writes the required line for a function named [name], with [modifier1] to [modifier6] in front.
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
        kind: FunctionKind,
        name: String,
    ): FunctionLine = requiredWriter.function(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6),
        kind, name,
    )

    /**
     * Writes the required line for a function named [name], with [modifier1] to [modifier7] in front.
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
        kind: FunctionKind,
        name: String,
    ): FunctionLine = requiredWriter.function(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7),
        kind, name,
    )
}

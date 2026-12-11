package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.requiredWriter

/**
 * The `required(...)` lines for an extension function: the receiver's type is written between `` `fun` `` and the name.
 *
 * They are written as the lines of [FunctionRequired] are, with the receiver added; the name is the part after the receiver.
 *
 * ## Errors
 *
 * Every `required(...)` here throws:
 *
 * - [KatachiKtFileContentModifierException] when no declaration can have the modifiers here.
 * - [KatachiKtFileContentPatternException] when `receiver` or `name` is not a pattern katachi reads.
 * - [KatachiKtFileContentLineException] when a value comes from another block.
 *
 * ## Example 1: an extension function of the scope the file defines
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *
 *     required(public, `fun`, "DeclarationContainerScope", "*")()  // public fun DeclarationContainerScope.xxx()
 * }
 * ```
 */
@ExperimentalKatachiApi
public sealed interface ExtensionFunctionRequired {
    /** Writes the required line for an extension function named [name] on a receiver matching [receiver], carrying no modifier (`public` and `final` aside). */
    public fun required(
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(emptyList(), kind, name, receiver)

    /** Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] in front. */
    public fun required(
        modifier1: Modifiers,
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1), kind, name, receiver)

    /** Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] and [modifier2] in front. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1, modifier2), kind, name, receiver)

    /** Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] to [modifier3] in front. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1, modifier2, modifier3), kind, name, receiver)

    /** Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] to [modifier4] in front. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1, modifier2, modifier3, modifier4), kind, name, receiver)

    /** Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] to [modifier5] in front. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(listOf(modifier1, modifier2, modifier3, modifier4, modifier5), kind, name, receiver)

    /** Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] to [modifier6] in front. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6),
        kind, name, receiver,
    )

    /** Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] to [modifier7] in front. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        kind: FunctionKind,
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7),
        kind, name, receiver,
    )

    /** Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] to [modifier8] in front. */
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
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8),
        kind, name, receiver,
    )

    /** Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] to [modifier9] in front. */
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
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9),
        kind, name, receiver,
    )

    /** Writes the required line for an extension function named [name] on a receiver matching [receiver], with [modifier1] to [modifier10] in front. */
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
        receiver: String,
        name: String,
    ): FunctionLine = requiredWriter.function(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9, modifier10),
        kind, name, receiver,
    )
}

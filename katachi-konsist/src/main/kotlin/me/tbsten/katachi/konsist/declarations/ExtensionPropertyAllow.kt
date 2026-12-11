package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.allowWriter

/**
 * The `allow(...)` lines for an extension property: the receiver's type is written between the kind and the name.
 *
 * They are written as the lines of [PropertyAllow] are, with the receiver added; the name is the part after the receiver.
 *
 * ## Errors
 *
 * Every `allow(...)` here throws:
 *
 * - [KatachiKtFileContentModifierException] when no declaration can have the modifiers here.
 * - [KatachiKtFileContentPatternException] when `receiver` or `name` is not a pattern katachi reads.
 * - [KatachiKtFileContentLineException] when a value comes from another block.
 *
 * ## Example 1: extension properties, by their receiver
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *
 *     allow(public, `val`, "User", "is*").type("Boolean")   // public val User.isAdmin: Boolean
 *     allow(`val`, "Context", "*")                          // any extension property of Context
 * }
 * ```
 */
@ExperimentalKatachiApi
public sealed interface ExtensionPropertyAllow {
    /** Writes the line for an extension property named [name] on a receiver matching [receiver], carrying no modifier (`public` and `final` aside). */
    public fun allow(
        kind: PropertyKind,
        receiver: String,
        name: String,
    ): PropertyLine = allowWriter.property(emptyList(), kind, name, receiver)

    /** Writes the line for an extension property named [name] on a receiver matching [receiver], with [modifier1] in front. */
    public fun allow(
        modifier1: Modifiers,
        kind: PropertyKind,
        receiver: String,
        name: String,
    ): PropertyLine = allowWriter.property(listOf(modifier1), kind, name, receiver)

    /** Writes the line for an extension property named [name] on a receiver matching [receiver], with [modifier1] and [modifier2] in front. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        kind: PropertyKind,
        receiver: String,
        name: String,
    ): PropertyLine = allowWriter.property(listOf(modifier1, modifier2), kind, name, receiver)

    /** Writes the line for an extension property named [name] on a receiver matching [receiver], with [modifier1] to [modifier3] in front. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        kind: PropertyKind,
        receiver: String,
        name: String,
    ): PropertyLine = allowWriter.property(listOf(modifier1, modifier2, modifier3), kind, name, receiver)

    /** Writes the line for an extension property named [name] on a receiver matching [receiver], with [modifier1] to [modifier4] in front. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        kind: PropertyKind,
        receiver: String,
        name: String,
    ): PropertyLine = allowWriter.property(listOf(modifier1, modifier2, modifier3, modifier4), kind, name, receiver)

    /** Writes the line for an extension property named [name] on a receiver matching [receiver], with [modifier1] to [modifier5] in front. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        kind: PropertyKind,
        receiver: String,
        name: String,
    ): PropertyLine = allowWriter.property(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5),
        kind, name, receiver,
    )

    /** Writes the line for an extension property named [name] on a receiver matching [receiver], with [modifier1] to [modifier6] in front. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        kind: PropertyKind,
        receiver: String,
        name: String,
    ): PropertyLine = allowWriter.property(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6),
        kind, name, receiver,
    )

    /** Writes the line for an extension property named [name] on a receiver matching [receiver], with [modifier1] to [modifier7] in front. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        kind: PropertyKind,
        receiver: String,
        name: String,
    ): PropertyLine = allowWriter.property(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7),
        kind, name, receiver,
    )

    /** Writes the line for an extension property named [name] on a receiver matching [receiver], with [modifier1] to [modifier8] in front. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        modifier8: Modifiers,
        kind: PropertyKind,
        receiver: String,
        name: String,
    ): PropertyLine = allowWriter.property(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8),
        kind, name, receiver,
    )

    /** Writes the line for an extension property named [name] on a receiver matching [receiver], with [modifier1] to [modifier9] in front. */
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
        kind: PropertyKind,
        receiver: String,
        name: String,
    ): PropertyLine = allowWriter.property(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9),
        kind, name, receiver,
    )

    /** Writes the line for an extension property named [name] on a receiver matching [receiver], with [modifier1] to [modifier10] in front. */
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
        kind: PropertyKind,
        receiver: String,
        name: String,
    ): PropertyLine = allowWriter.property(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9, modifier10),
        kind, name, receiver,
    )
}

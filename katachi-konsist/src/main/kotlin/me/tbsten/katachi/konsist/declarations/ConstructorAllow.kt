package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.DeclarationKindName
import me.tbsten.katachi.konsist.declarations.internal.allowWriter

/**
 * The `allow(...)` lines of the secondary constructors of a class; the parameters are written after the line
 * as with a function.
 *
 * ## Errors
 *
 * Every `allow(...)` here throws:
 *
 * - [KatachiKtFileContentModifierException] when a modifier is one no constructor carries.
 *
 * ## Example 1: a private constructor taking a token
 * ```kt
 * allow(`class`, "Session") { allow(private, constructor)("token: String") }
 * ```
 */
@ExperimentalKatachiApi
public sealed interface ConstructorAllow {
    /** Allows secondary constructors; the parameters are written after it as with a function: `allow(constructor)("id: Int")`. */
    public fun allow(kind: ConstructorKind): ConstructorLine =
        ConstructorLine(allowWriter.member(emptyList(), kind.word, DeclarationKindName.Constructor, "*"))

    /** Allows secondary constructors, with [modifier1] in front, such as `private` or `annotated("Inject")`. */
    public fun allow(
        modifier1: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(allowWriter.member(listOf(modifier1), kind.word, DeclarationKindName.Constructor, "*"))

    /** Allows secondary constructors, with [modifier1] and [modifier2] in front, such as `private` or `annotated("Inject")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(allowWriter.member(listOf(modifier1, modifier2), kind.word, DeclarationKindName.Constructor, "*"))

    /** Allows secondary constructors, with [modifier1] to [modifier3] in front, such as `private` or `annotated("Inject")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(allowWriter.member(listOf(modifier1, modifier2, modifier3), kind.word, DeclarationKindName.Constructor, "*"))

    /** Allows secondary constructors, with [modifier1] to [modifier4] in front, such as `private` or `annotated("Inject")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4), kind.word, DeclarationKindName.Constructor, "*"))

    /** Allows secondary constructors, with [modifier1] to [modifier5] in front, such as `private` or `annotated("Inject")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5), kind.word, DeclarationKindName.Constructor, "*"))

    /** Allows secondary constructors, with [modifier1] to [modifier6] in front, such as `private` or `annotated("Inject")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6), kind.word, DeclarationKindName.Constructor, "*"))

    /** Allows secondary constructors, with [modifier1] to [modifier7] in front, such as `private` or `annotated("Inject")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7), kind.word, DeclarationKindName.Constructor, "*"))

    /** Allows secondary constructors, with [modifier1] to [modifier8] in front, such as `private` or `annotated("Inject")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        modifier8: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8), kind.word, DeclarationKindName.Constructor, "*"))

    /** Allows secondary constructors, with [modifier1] to [modifier9] in front, such as `private` or `annotated("Inject")`. */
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
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9), kind.word, DeclarationKindName.Constructor, "*"))

    /** Allows secondary constructors, with [modifier1] to [modifier10] in front, such as `private` or `annotated("Inject")`. */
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
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9, modifier10), kind.word, DeclarationKindName.Constructor, "*"))
}

package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.DeclarationKindName
import me.tbsten.katachi.konsist.declarations.internal.requiredWriter

/**
 * The `required(...)` lines of the secondary constructors of a class: a constructor the line matches has to
 * be there, and is allowed. The parameters are written after the line as with a function.
 *
 * ## Errors
 *
 * Every `required(...)` here throws:
 *
 * - [KatachiKtFileContentModifierException] when a modifier is one no constructor carries.
 *
 * ## Example 1: a class that has to have a private constructor taking a token
 * ```kt
 * allow(`class`, "Session") { required(private, constructor)("token: String") }
 * ```
 */
@ExperimentalKatachiApi
public sealed interface ConstructorRequired {
    /** Requires a secondary constructor; the parameters are written after it as with a function: `required(constructor)("id: Int")`. */
    public fun required(kind: ConstructorKind): ConstructorLine =
        ConstructorLine(requiredWriter.member(emptyList(), kind.word, DeclarationKindName.Constructor, "*"))

    /** Requires a secondary constructor, with [modifier1] in front, such as `private` or `annotated("Inject")`. */
    public fun required(
        modifier1: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(requiredWriter.member(listOf(modifier1), kind.word, DeclarationKindName.Constructor, "*"))

    /** Requires a secondary constructor, with [modifier1] and [modifier2] in front, such as `private` or `annotated("Inject")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(requiredWriter.member(listOf(modifier1, modifier2), kind.word, DeclarationKindName.Constructor, "*"))

    /** Requires a secondary constructor, with [modifier1] to [modifier3] in front, such as `private` or `annotated("Inject")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3), kind.word, DeclarationKindName.Constructor, "*"))

    /** Requires a secondary constructor, with [modifier1] to [modifier4] in front, such as `private` or `annotated("Inject")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4), kind.word, DeclarationKindName.Constructor, "*"))

    /** Requires a secondary constructor, with [modifier1] to [modifier5] in front, such as `private` or `annotated("Inject")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5), kind.word, DeclarationKindName.Constructor, "*"))

    /** Requires a secondary constructor, with [modifier1] to [modifier6] in front, such as `private` or `annotated("Inject")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6), kind.word, DeclarationKindName.Constructor, "*"))

    /** Requires a secondary constructor, with [modifier1] to [modifier7] in front, such as `private` or `annotated("Inject")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7), kind.word, DeclarationKindName.Constructor, "*"))

    /** Requires a secondary constructor, with [modifier1] to [modifier8] in front, such as `private` or `annotated("Inject")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        modifier8: Modifiers,
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8), kind.word, DeclarationKindName.Constructor, "*"))

    /** Requires a secondary constructor, with [modifier1] to [modifier9] in front, such as `private` or `annotated("Inject")`. */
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
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9), kind.word, DeclarationKindName.Constructor, "*"))

    /** Requires a secondary constructor, with [modifier1] to [modifier10] in front, such as `private` or `annotated("Inject")`. */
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
        kind: ConstructorKind,
    ): ConstructorLine = ConstructorLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9, modifier10), kind.word, DeclarationKindName.Constructor, "*"))
}

package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.requiredWriter

/**
 * The overloads of [FunInterfaceRequired] that come after its first ones, kept in a file of their own to stay short.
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
public sealed interface FunInterfaceRequiredPart2 {
    /**
     * Writes the required line for a fun interface named [name], with [modifier1] to [modifier7] in front.
     *
     * @throws KatachiKtFileContentModifierException when [kind] holds no interface, or no declaration can have
     *   the modifiers here.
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
        fn: FunctionKind,
        kind: TypeKind,
        name: String,
        body: (ClassBodyScope.() -> Unit)? = null,
    ): TypeLine = requiredWriter.funInterface(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7),
        fn, kind, name, body,
    )

    /**
     * Writes the required line for a fun interface named [name], with [modifier1] to [modifier8] in front.
     *
     * @throws KatachiKtFileContentModifierException when [kind] holds no interface, or no declaration can have
     *   the modifiers here.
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
        fn: FunctionKind,
        kind: TypeKind,
        name: String,
        body: (ClassBodyScope.() -> Unit)? = null,
    ): TypeLine = requiredWriter.funInterface(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8),
        fn, kind, name, body,
    )

    /**
     * Writes the required line for a fun interface named [name], with [modifier1] to [modifier9] in front.
     *
     * @throws KatachiKtFileContentModifierException when [kind] holds no interface, or no declaration can have
     *   the modifiers here.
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
        fn: FunctionKind,
        kind: TypeKind,
        name: String,
        body: (ClassBodyScope.() -> Unit)? = null,
    ): TypeLine = requiredWriter.funInterface(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9),
        fn, kind, name, body,
    )

    /**
     * Writes the required line for a fun interface named [name], with [modifier1] to [modifier10] in front.
     *
     * @throws KatachiKtFileContentModifierException when [kind] holds no interface, or no declaration can have
     *   the modifiers here.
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
        fn: FunctionKind,
        kind: TypeKind,
        name: String,
        body: (ClassBodyScope.() -> Unit)? = null,
    ): TypeLine = requiredWriter.funInterface(
        listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9, modifier10),
        fn, kind, name, body,
    )
}

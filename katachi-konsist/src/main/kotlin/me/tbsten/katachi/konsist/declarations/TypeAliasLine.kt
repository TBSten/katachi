package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.DeclarationLineBuilder
import me.tbsten.katachi.konsist.declarations.internal.writeKDoc
import me.tbsten.katachi.konsist.declarations.internal.writeTypeParameters

/**
 * A type alias line just written, which the calls chained after it change.
 *
 * ## Example 1: type aliases that may be there
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *     allow(`typealias`, "*Key")
 * }
 * ```
 */
@ExperimentalKatachiApi
public class TypeAliasLine internal constructor(
    internal val line: DeclarationLineBuilder,
) {
    /**
     * Lets the names matching [names] through this prohibited line.
     *
     * ## Example 1: no type alias but one
     * ```kt
     * not.allow(`typealias`, "*").except("Callback")
     * ```
     *
     * @throws KatachiKtFileContentLineException on a line that does not start with `not.`, or when
     *   no name is given.
     */
    public fun except(vararg names: String): TypeAliasLine {
        line.addExcept(names.toList())
        return this
    }

    /**
     * Requires the type alias to stand for [type]. It is matched against the type written in the source, ignoring
     * package names and spaces. A line without `.type(...)` asks nothing about it, as on a property line.
     *
     * ## Example 1: handlers that take one argument
     * ```kt
     * allow(`typealias`, "*Handler").type("(*) -> Unit")
     * ```
     *
     * @throws KatachiKtFileContentLineException when the type was already written.
     * @throws KatachiKtFileContentPatternException when [type] is not a pattern katachi reads.
     */
    public fun type(type: String): TypeAliasLine {
        line.writeChainedPropertyType(type)
        return this
    }

    /**
     * Requires exactly these type parameters, in order: a name pattern, after the `reified`, `in` or `out` it has to carry,
     * and a bound after `:` that one of its bounds (after `:` or in a `where` clause) has to match. `"T"` matches `reified T`
     * and `T : Any` too, as what is not written is not asked about; `.typeParameters()` asks for none. A line without
     * `.typeParameters(...)` asks nothing about them.
     *
     * ## Example 1: a generic alias
     * ```kt
     * allow(`typealias`, "Handler").type("(T) -> Unit").typeParameters("T")
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, or when a type parameter has no name, or nothing after its `:`.
     * @throws KatachiKtFileContentPatternException when a name or a bound is not a pattern katachi reads.
     */
    public fun typeParameters(vararg parameters: String): TypeAliasLine {
        line.writeTypeParameters(parameters.toList())
        return this
    }

    /**
     * Requires a KDoc (`/** ... */`) on the declaration. A line without `.kdoc()` asks nothing about it.
     *
     * ## Example 1: documented declarations
     * ```kt
     * allow(public, `typealias`, "*").kdoc()
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice.
     */
    public fun kdoc(): TypeAliasLine {
        line.writeKDoc()
        return this
    }

    /** Asks the line to hold a number of declarations in [range], as [TypeLine.count] does. */
    public fun count(range: IntRange): TypeAliasLine {
        line.writeCount(range)
        return this
    }

    /** Asks the line to hold at least [min] and at most [max] declarations, as [TypeLine.count] does; a bound left out asks nothing. */
    public fun count(min: Int? = null, max: Int? = null): TypeAliasLine {
        line.writeCount(min, max)
        return this
    }

    /** The line as written so far. */
    override fun toString(): String = line.text
}

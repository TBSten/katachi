package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.DeclarationLineBuilder
import me.tbsten.katachi.konsist.declarations.internal.writeKDoc

/**
 * An enum entry line just written.
 *
 * ## Example 1: documented entries
 * ```kt
 * allow(enum, `class`, "Color") { allow(entry, "*").kdoc() }
 * ```
 */
@ExperimentalKatachiApi
public class EntryLine internal constructor(
    internal val line: DeclarationLineBuilder,
) {
    /**
     * Requires a KDoc on the entry.
     *
     * @throws KatachiKtFileContentLineException when written twice.
     */
    public fun kdoc(): EntryLine {
        line.writeKDoc()
        return this
    }

    /** Asks the line to hold a number of declarations in [range], as [TypeLine.count] does. */
    public fun count(range: IntRange): EntryLine {
        line.writeCount(range)
        return this
    }

    /** Asks the line to hold at least [min] and at most [max] declarations, as [TypeLine.count] does; a bound left out asks nothing. */
    public fun count(min: Int? = null, max: Int? = null): EntryLine {
        line.writeCount(min, max)
        return this
    }

    /** The line as written so far. */
    override fun toString(): String = line.text
}

/**
 * A secondary constructor line just written, whose parameters are written after it as with a function.
 *
 * ## Example 1: a private constructor taking a token
 * ```kt
 * allow(`class`, "Session") { allow(private, constructor)("token: String") }
 * ```
 */
@ExperimentalKatachiApi
public class ConstructorLine internal constructor(
    internal val line: DeclarationLineBuilder,
) {
    /**
     * Requires exactly these parameters, in order, each written `"name: Type"`; `()` is no parameter.
     *
     * @throws KatachiKtFileContentLineException when the parameters were already written, or when a parameter is not
     *   `"name: Type"`.
     * @throws KatachiKtFileContentPatternException when a name or a type is not a pattern katachi reads.
     */
    public operator fun invoke(vararg parameters: String): ConstructorLine {
        line.writeParameters(parameters.toList())
        return this
    }

    /**
     * Asks nothing about the parameters, the same as writing none.
     *
     * @throws KatachiKtFileContentLineException when the parameters were already written.
     */
    public operator fun invoke(args: AnyArgs): ConstructorLine {
        line.writeParameters(null)
        return this
    }

    /**
     * Requires a KDoc on the constructor.
     *
     * @throws KatachiKtFileContentLineException when written twice.
     */
    public fun kdoc(): ConstructorLine {
        line.writeKDoc()
        return this
    }

    /** Asks the line to hold a number of declarations in [range], as [TypeLine.count] does. */
    public fun count(range: IntRange): ConstructorLine {
        line.writeCount(range)
        return this
    }

    /** Asks the line to hold at least [min] and at most [max] declarations, as [TypeLine.count] does; a bound left out asks nothing. */
    public fun count(min: Int? = null, max: Int? = null): ConstructorLine {
        line.writeCount(min, max)
        return this
    }

    /** The line as written so far. */
    override fun toString(): String = line.text
}

/**
 * An `init { }` block line just written.
 *
 * ## Example 1: allow init blocks
 * ```kt
 * allow(`class`, "Session") { allow(init) }
 * ```
 */
@ExperimentalKatachiApi
public class InitLine internal constructor(
    internal val line: DeclarationLineBuilder,
) {
    /** Asks the line to hold a number of declarations in [range], as [TypeLine.count] does. */
    public fun count(range: IntRange): InitLine {
        line.writeCount(range)
        return this
    }

    /** Asks the line to hold at least [min] and at most [max] declarations, as [TypeLine.count] does; a bound left out asks nothing. */
    public fun count(min: Int? = null, max: Int? = null): InitLine {
        line.writeCount(min, max)
        return this
    }

    /** The line as written so far. */
    override fun toString(): String = line.text
}

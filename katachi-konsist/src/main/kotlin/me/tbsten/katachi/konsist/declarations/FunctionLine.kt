package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.BodyKind
import me.tbsten.katachi.konsist.declarations.internal.DeclarationLineBuilder
import me.tbsten.katachi.konsist.declarations.internal.writeBodyKind
import me.tbsten.katachi.konsist.declarations.internal.writeContext
import me.tbsten.katachi.konsist.declarations.internal.writeKDoc
import me.tbsten.katachi.konsist.declarations.internal.writeTypeParameters

/**
 * A function line just written, which the calls chained after it change: parameters, the return
 * type, what a prohibited line lets through.
 *
 * A parameter is written the way Kotlin writes it, `"name: Type"`: a name pattern and a type
 * pattern, split at the first `:`. `"*: String"` accepts any name and `"id: *"` any type.
 *
 * ## Example 1: parameters and return types
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *     allow(`fun`, "load")()                                // no parameter
 *     allow(`fun`, "save")("name: String", "count: Int")    // these parameters, in order
 *     allow(`fun`, "find*")("*Id: String")                  // a name pattern too
 *     allow(`fun`, "on*")("*: String")                      // any name, a String
 *     allow(`fun`, "on*")(anyArgs())                        // any parameters, the same as writing none
 *     allow(public, `fun`, "on*")().returns("Unit")
 *     not.allow(public, `fun`, "*").except("invoke")        // no public function but invoke
 * }
 * ```
 */
@ExperimentalKatachiApi
public class FunctionLine internal constructor(
    internal val line: DeclarationLineBuilder,
) {
    /**
     * Requires exactly these parameters, in order, each written `"name: Type"`; `()` is no
     * parameter. A parameter matches when its name matches the part before the first `:` and its
     * type the part after it; spaces around either part are ignored. `vararg`, `noinline` and
     * `crossinline` in front (`"vararg xs: Int"`) are asked for when written, and so is a default value after
     * `=` (`"force: Boolean = *"`); what is not written is not looked at. Context parameters are asked with
     * [context]. The receiver of an extension is not a
     * parameter: it is written before the name, as in `` allow(`fun`, "User", "to*") ``.
     *
     * @throws KatachiKtFileContentLineException when the parameters were already written, or when a
     *   parameter is not `"name: Type"`: no `:`, nothing before it, or nothing after it.
     * @throws KatachiKtFileContentPatternException when a name or a type is not a pattern katachi reads.
     */
    public operator fun invoke(vararg parameters: String): FunctionLine {
        line.writeParameters(parameters.toList())
        return this
    }

    /**
     * Asks nothing about the parameters, the same as writing none, for a line that reads better
     * with it: ``allow(`fun`, "on*")(anyArgs())``.
     *
     * @throws KatachiKtFileContentLineException when the parameters were already written.
     */
    public operator fun invoke(args: AnyArgs): FunctionLine {
        line.writeParameters(null)
        return this
    }

    /**
     * Requires the return type [type]. A block body that writes none returns `Unit`; an expression
     * body that writes none matches no return type.
     *
     * ## Example 1: functions returning Unit
     * ```kt
     * allow(`fun`, "on*")().returns("Unit")
     * ```
     *
     * @throws KatachiKtFileContentLineException when the return type was already written.
     * @throws KatachiKtFileContentPatternException when [type] is not a pattern katachi reads.
     */
    public fun returns(type: String): FunctionLine {
        line.writeReturnType(type)
        return this
    }

    /**
     * Lets the names matching [names] through this prohibited line.
     *
     * @throws KatachiKtFileContentLineException on a line that does not start with `not.`, or when
     *   no name is given.
     */
    public fun except(vararg names: String): FunctionLine {
        line.addExcept(names.toList())
        return this
    }

    /**
     * Requires exactly these context parameters, in order, each written `"name: Type"` as with the parameters: the
     * declaration `context(logger: Logger) fun log()` matches `.context("logger: Logger")`, and `.context()` asks for none.
     * A context receiver (`context(Logger)`) is named `_`, so `"_: Logger"` matches it. A line without `.context(...)`
     * asks nothing about them.
     *
     * ## Example 1: declarations that need a logger in their context
     * ```kt
     * allow(`fun`, "log*")(anyArgs()).context("*: Logger")
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, or when a parameter is not `"name: Type"`.
     * @throws KatachiKtFileContentPatternException when a name or a type is not a pattern katachi reads.
     */
    public fun context(vararg parameters: String): FunctionLine {
        line.writeContext(parameters.toList())
        return this
    }

    /**
     * Requires exactly these type parameters, in order, as [TypeLine.typeParameters] does.
     *
     * ## Example 1: a reified function
     * ```kt
     * allow(inline, `fun`, "get*")(anyArgs()).typeParameters("reified T")
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, or when a type parameter has no name, or nothing after its `:`.
     * @throws KatachiKtFileContentPatternException when a name or a bound is not a pattern katachi reads.
     */
    public fun typeParameters(vararg parameters: String): FunctionLine {
        line.writeTypeParameters(parameters.toList())
        return this
    }

    /**
     * Requires a KDoc on the declaration, as [TypeLine.kdoc] does.
     *
     * @throws KatachiKtFileContentLineException when written twice.
     */
    public fun kdoc(): FunctionLine {
        line.writeKDoc()
        return this
    }

    /**
     * Requires an expression body (`fun f() = ...`). A line without `.expressionBody()`, `.blockBody()` or `.noBody()` asks nothing about the body.
     *
     * ## Example 1: predicates written as one expression
     * ```kt
     * allow(`fun`, "is*")(anyArgs()).expressionBody()
     * ```
     *
     * @throws KatachiKtFileContentLineException when one of the three is already written.
     */
    public fun expressionBody(): FunctionLine {
        line.writeBodyKind(BodyKind.Expression)
        return this
    }

    /**
     * Requires a block body (`fun f() { ... }`). A line without `.expressionBody()`, `.blockBody()` or `.noBody()` asks nothing about the body.
     *
     * ## Example 1: runners written as a block
     * ```kt
     * allow(`fun`, "run*")(anyArgs()).blockBody()
     * ```
     *
     * @throws KatachiKtFileContentLineException when one of the three is already written.
     */
    public fun blockBody(): FunctionLine {
        line.writeBodyKind(BodyKind.Block)
        return this
    }

    /**
     * Requires no body, as an abstract or `expect` function has. A line without `.expressionBody()`, `.blockBody()` or `.noBody()` asks nothing about the body.
     *
     * ## Example 1: abstract functions without a body
     * ```kt
     * allow(abstract, `fun`, "*")(anyArgs()).noBody()
     * ```
     *
     * @throws KatachiKtFileContentLineException when one of the three is already written.
     */
    public fun noBody(): FunctionLine {
        line.writeBodyKind(BodyKind.None)
        return this
    }

    /** Asks the line to hold a number of declarations in [range], as [TypeLine.count] does. */
    public fun count(range: IntRange): FunctionLine {
        line.writeCount(range)
        return this
    }

    /** Asks the line to hold at least [min] and at most [max] declarations, as [TypeLine.count] does; a bound left out asks nothing. */
    public fun count(min: Int? = null, max: Int? = null): FunctionLine {
        line.writeCount(min, max)
        return this
    }

    /** The line as written so far. */
    override fun toString(): String = line.text
}

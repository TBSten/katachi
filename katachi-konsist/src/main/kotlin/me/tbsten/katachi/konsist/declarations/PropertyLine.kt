package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.DeclarationLineBuilder
import me.tbsten.katachi.konsist.declarations.internal.writeBackingField
import me.tbsten.katachi.konsist.declarations.internal.writeContext
import me.tbsten.katachi.konsist.declarations.internal.writeDelegate
import me.tbsten.katachi.konsist.declarations.internal.writeGetter
import me.tbsten.katachi.konsist.declarations.internal.writeKDoc
import me.tbsten.katachi.konsist.declarations.internal.writeSetter
import me.tbsten.katachi.konsist.declarations.internal.writeTypeParameters

/**
 * A property line just written, which the calls chained after it change.
 *
 * ## Example 1: a property that may be there, and a prohibited one
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *     allow(`class`, fileName) {
 *         allow(`val`, "isLoading").type("Boolean")
 *         not.allow(public, `var`, "*").except("isEnabled")   // no public mutable property but one
 *     }
 * }
 * ```
 */
@ExperimentalKatachiApi
public class PropertyLine internal constructor(
    internal val line: DeclarationLineBuilder,
) {
    /**
     * Requires the type [type]. It is matched against the type written in the source, ignoring
     * package names and spaces; an inferred type (`val count = 0`) matches no type. A line without
     * `.type(...)` asks nothing about the type, as `.returns(...)` on a function line.
     *
     * ## Example 1: flags, and an extension property by its receiver
     * ```kt
     * allow(`val`, "is*").type("Boolean")
     * allow(public, `val`, "User", "displayName").type("String")   // public val User.displayName: String
     * ```
     *
     * @throws KatachiKtFileContentLineException when the type was already written.
     * @throws KatachiKtFileContentPatternException when [type] is not a pattern katachi reads.
     */
    public fun type(type: String): PropertyLine {
        line.writeChainedPropertyType(type)
        return this
    }

    /**
     * Lets the names matching [names] through this prohibited line.
     *
     * @throws KatachiKtFileContentLineException on a line that does not start with `not.`, or when
     *   no name is given.
     */
    public fun except(vararg names: String): PropertyLine {
        line.addExcept(names.toList())
        return this
    }

    /**
     * Requires exactly these context parameters, in order, as [FunctionLine.context] does: the declaration
     * `context(logger: Logger) val tag: String` matches `.context("logger: Logger")`.
     *
     * ## Example 1: properties that need a logger in their context
     * ```kt
     * allow(`val`, "*").type("String").context("*: Logger")
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, or when a parameter is not `"name: Type"`.
     * @throws KatachiKtFileContentPatternException when a name or a type is not a pattern katachi reads.
     */
    public fun context(vararg parameters: String): PropertyLine {
        line.writeContext(parameters.toList())
        return this
    }

    /**
     * Requires exactly these type parameters, in order, as [TypeLine.typeParameters] does.
     *
     * ## Example 1: a generic extension property
     * ```kt
     * allow(`val`, "List<T>", "second").type("T").typeParameters("T")
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, or when a type parameter has no name, or nothing after its `:`.
     * @throws KatachiKtFileContentPatternException when a name or a bound is not a pattern katachi reads.
     */
    public fun typeParameters(vararg parameters: String): PropertyLine {
        line.writeTypeParameters(parameters.toList())
        return this
    }

    /**
     * Requires a getter written in the declaration (`get() = ...`). A line without `.getter()` asks nothing about it.
     *
     * ## Example 1: computed properties
     * ```kt
     * allow(`val`, "is*").type("Boolean").getter()
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice.
     */
    public fun getter(): PropertyLine {
        line.writeGetter()
        return this
    }

    /**
     * Requires a setter written in the declaration, with a body (`set(value) { ... }`) or without one (`private set`).
     * A line without `.setter(...)` asks nothing about it.
     *
     * ## Example 1: a var with a custom setter, and state only the class itself changes
     * ```kt
     * allow(`var`, "text").type("String").setter()
     * allow(`var`, "*").setter(private)
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, or on a line of `val` only.
     */
    public fun setter(): PropertyLine {
        line.writeSetter(null)
        return this
    }

    /**
     * Requires a setter written in the declaration that carries [modifiers]: one visibility, such as `private`.
     * `public` is carried by a setter that writes no visibility, as in Kotlin.
     *
     * @throws KatachiKtFileContentLineException when written twice, on a line of `val` only, or when [modifiers] is not
     *   one set of modifiers (an `or`, `.optional()` or `annotated(...)`).
     */
    public fun setter(modifiers: Modifiers): PropertyLine {
        line.writeSetter(modifiers)
        return this
    }

    /**
     * Requires the property to be delegated (`by ...`) to what [name] matches: the name of the call or the value
     * delegated to, as in `by lazy { ... }` (`lazy`) or `by viewModels()` (`viewModels`). A line without
     * `.delegatedBy(...)` asks nothing about it.
     *
     * ## Example 1: lazily computed properties
     * ```kt
     * allow(`val`, "*").delegatedBy("lazy")
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice.
     * @throws KatachiKtFileContentPatternException when [name] is not a pattern katachi reads.
     */
    public fun delegatedBy(name: String): PropertyLine {
        line.writeDelegate(name)
        return this
    }

    /**
     * Requires an explicit backing field (`field = ...` under the property), whose written type matches [type] when
     * given: `.backingField("MutableStateFlow<*>")` asks for `field: MutableStateFlow<...> = ...`.
     * A line without `.backingField(...)` asks nothing about it.
     *
     * ## Example 1: a read-only view of mutable state
     * ```kt
     * allow(`val`, "uiState").type("StateFlow<*>").backingField("MutableStateFlow<*>")
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice.
     * @throws KatachiKtFileContentPatternException when [type] is not a pattern katachi reads.
     */
    public fun backingField(type: String? = null): PropertyLine {
        line.writeBackingField(type)
        return this
    }

    /**
     * Requires a KDoc on the declaration, as [TypeLine.kdoc] does.
     *
     * @throws KatachiKtFileContentLineException when written twice.
     */
    public fun kdoc(): PropertyLine {
        line.writeKDoc()
        return this
    }

    /** Asks the line to hold a number of declarations in [range], as [TypeLine.count] does. */
    public fun count(range: IntRange): PropertyLine {
        line.writeCount(range)
        return this
    }

    /** Asks the line to hold at least [min] and at most [max] declarations, as [TypeLine.count] does; a bound left out asks nothing. */
    public fun count(min: Int? = null, max: Int? = null): PropertyLine {
        line.writeCount(min, max)
        return this
    }

    /** The line as written so far. */
    override fun toString(): String = line.text
}

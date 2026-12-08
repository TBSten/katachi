package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.konsist.declarations.internal.writePrimaryConstructor
import me.tbsten.katachi.konsist.declarations.internal.writeBackingField
import me.tbsten.katachi.konsist.declarations.internal.writeDelegate
import me.tbsten.katachi.konsist.declarations.internal.writeSetter
import me.tbsten.katachi.konsist.declarations.internal.writeGetter
import me.tbsten.katachi.konsist.declarations.internal.writeBodyKind
import me.tbsten.katachi.konsist.declarations.internal.writeKDoc
import me.tbsten.katachi.konsist.declarations.internal.writeTypeParameters
import me.tbsten.katachi.konsist.declarations.internal.writeContext
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.BodyKind
import me.tbsten.katachi.konsist.declarations.internal.DeclarationLineBuilder

/**
 * A class, interface or object line just written, which the calls chained after it change:
 * supertypes, members, what a prohibited line lets through.
 *
 * ## Example 1: a view model named after the file, with its supertype and members
 * ```kt
 * ktFileContent {
 *     `package`("com.example.feature.**")
 *     `import`("**")
 *
 *     required(annotated("HiltViewModel"), public, `class`, fileName).superclass("ViewModel") {
 *         required(public, `val`, "uiState").type("StateFlow<*>")
 *         allow(private, anythingElse)
 *     }
 *     allow(`object`, "*Preview")
 *     allow(`class`, "*") { allow(anythingElse) }
 *     not.allow(`class`, "*Impl").except("LegacyImpl")
 * }
 * ```
 */
@ExperimentalKatachiApi
public class TypeLine internal constructor(
    internal val line: DeclarationLineBuilder,
) {
    /**
     * Requires each of [names] among the declaration's supertypes -- a class it extends or an
     * interface it implements. A name without `<...>` matches whatever type arguments the supertype
     * has. [body] is the allow list of the declaration's members; a line given no `{ }` at all
     * allows no member.
     *
     * A name is a glob in which `*` stands for zero or more characters, so `"*NavKey"` matches
     * `NavKey` itself as well as `StartupNavKey`. To list the candidates, put them in braces:
     * `"{StartupNavKey,*NavKey}"`, or for names that do not overlap, `"{NavKey,*Route}"`.
     *
     * ## Example 1: the default implementation of the interface the file is named after
     * ```kt
     * allow(`class`, "Default$fileName").superclass(fileName) { allow(override, `fun`, "invoke") }
     * ```
     *
     * @throws KatachiKtFileContentLineException when no name is given, or when [body] is given a
     *   second time.
     * @throws KatachiKtFileContentPatternException when a name is not a pattern katachi reads.
     */
    public fun superclass(vararg names: String, body: (ClassBodyScope.() -> Unit)? = null): TypeLine {
        line.addSuperclasses(names.toList())
        if (body != null) line.writeBody(body)
        return this
    }

    /**
     * Lets the names matching [names] through this prohibited line.
     *
     * ## Example 1: no `*Impl` class but one
     * ```kt
     * not.allow(`class`, "*Impl").except("LegacyImpl")
     * ```
     *
     * @throws KatachiKtFileContentLineException on a line that does not start with `not.`, or when
     *   no name is given.
     */
    public fun except(vararg names: String): TypeLine {
        line.addExcept(names.toList())
        return this
    }

    /**
     * Requires exactly these type parameters, in order: a name pattern, after the `reified`, `in` or `out` it has to carry,
     * and a bound after `:` that one of its bounds (after `:` or in a `where` clause) has to match. `"T"` matches `reified T`
     * and `T : Any` too, as what is not written is not asked about; `.typeParameters()` asks for none. A line without
     * `.typeParameters(...)` asks nothing about them.
     *
     * ## Example 1: a class with one type parameter bounded by Any
     * ```kt
     * allow(`class`, "*Holder").typeParameters("T : Any")
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, or when a type parameter has no name, or nothing after its `:`.
     * @throws KatachiKtFileContentPatternException when a name or a bound is not a pattern katachi reads.
     */
    public fun typeParameters(vararg parameters: String): TypeLine {
        line.writeTypeParameters(parameters.toList())
        return this
    }

    /**
     * Requires the primary constructor to have exactly these parameters, in order. A parameter is written as with a function,
     * `"name: Type"`, and also with the `val` or `var` it is written with: `"val id: Int"` is a property, while `"id: Int"`
     * is a parameter that is not one. A class writing no primary constructor has one with no parameter.
     * A line without `.primaryConstructor(...)` asks nothing about it.
     *
     * ## Example 1: a value class around one string
     * The `val value` is a member too, so the line allows it in its `{ }`: this call only checks the parameters.
     * ```kt
     * allow(value, `class`, "*Id") { allow(`val`, "value") }.primaryConstructor("val value: String")
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, on a line with no `class`, or when a parameter is not
     *   `"name: Type"`.
     * @throws KatachiKtFileContentPatternException when a name or a type is not a pattern katachi reads.
     */
    public fun primaryConstructor(vararg parameters: String): TypeLine {
        line.writePrimaryConstructor(null, parameters.toList())
        return this
    }

    /**
     * Requires the primary constructor to carry [modifiers] (one visibility, such as `private`) and to have exactly these
     * parameters, as in [primaryConstructor]. `public` is carried by a constructor that writes no visibility, as in Kotlin.
     *
     * ## Example 1: a class only its factory creates
     * ```kt
     * allow(`class`, "*Session").primaryConstructor(private, "config: Config")
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, on a line with no `class`, when [modifiers] is not
     *   one set of modifiers (an `or`, `.optional()` or `annotated(...)`), or when a parameter is not `"name: Type"`.
     * @throws KatachiKtFileContentPatternException when a name or a type is not a pattern katachi reads.
     */
    public fun primaryConstructor(modifiers: Modifiers, vararg parameters: String): TypeLine {
        line.writePrimaryConstructor(modifiers, parameters.toList())
        return this
    }

    /**
     * Requires the primary constructor to carry [modifiers], whatever its parameters are.
     *
     * ## Example 1: a private constructor with any parameters
     * ```kt
     * allow(`class`, "*Session").primaryConstructor(private, anyArgs())
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, on a line with no `class`, or when [modifiers] is
     *   not one set of modifiers.
     */
    public fun primaryConstructor(modifiers: Modifiers, args: AnyArgs): TypeLine {
        line.writePrimaryConstructor(modifiers, null)
        return this
    }

    /**
     * Requires a KDoc (`/** ... */`) on the declaration. A line without `.kdoc()` asks nothing about it.
     *
     * ## Example 1: documented declarations
     * ```kt
     * allow(public, `class`, "*").kdoc()
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice.
     */
    public fun kdoc(): TypeLine {
        line.writeKDoc()
        return this
    }

    /**
     * Asks the line to hold a number of declarations in [range]: the declarations of the list it allows, counted for each line
     * that allows them. A line without `.count(...)` holds any number for `allow(...)` and at least one for `required(...)`;
     * a lower bound written here replaces both, so `allow(...).count(2..10)` also asks for at least two.
     *
     * ## Example 1: two to ten functions
     * ```kt
     * allow(`fun`, "*")().count(2..10)
     * ```
     *
     * ## Example 2: exactly one `...Screen` class, which `required(...)` already asks for at least once
     * ```kt
     * required(`class`, "*Screen").count(1..1)
     * ```
     *
     * ## Example 3: none or up to three listeners in a class body
     * ```kt
     * allow(`class`, "Host") {
     *     allow(`fun`, "on*")().count(0..3)
     * }
     * ```
     *
     * ## Example 4: a line without `.count(...)` for comparison
     * ```kt
     * allow(`fun`, "*")()          // any number of them, including none
     * required(`fun`, "*")()       // one or more
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, on a line that starts with `not.`, or when no number of
     *   declarations is in [range] (an empty range, a negative minimum, or a maximum below one).
     */
    public fun count(range: IntRange): TypeLine {
        line.writeCount(range)
        return this
    }

    /**
     * [count] with a bound on one side or both: `.count(min = 3)` is three or more, `.count(max = 2)` is none to two (or one to two
     * for `required(...)`).
     *
     * ## Example 1: at most one class
     * ```kt
     * allow(`class`, "*").count(max = 1)
     * ```
     *
     * ## Example 2: at least three constants
     * ```kt
     * allow(const, `val`, "*").count(min = 3)
     * ```
     *
     * ## Example 3: one to four `...Action` classes, both bounds written
     * ```kt
     * required(`class`, "*Action").count(min = 1, max = 4)
     * ```
     *
     * ## Example 4: at most two secondary constructors, in a class body
     * ```kt
     * allow(`class`, "User") {
     *     allow(constructor)("id: String").count(max = 2)
     * }
     * ```
     *
     * @throws KatachiKtFileContentLineException when no bound is written, when written twice, on a line that starts with `not.`,
     *   or when no number of declarations is in the bounds.
     */
    public fun count(min: Int? = null, max: Int? = null): TypeLine {
        line.writeCount(min, max)
        return this
    }

    /** The line as written so far. */
    override fun toString(): String = line.text
}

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
     * with it.
     *
     * ## Example 1: any parameters
     * ```kt
     * allow(`fun`, "on*")(anyArgs())
     * ```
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
     * ## Example 1: no public function but `invoke`
     * ```kt
     * not.allow(public, `fun`, "*").except("invoke")
     * ```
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
     * Requires exactly these type parameters, in order: a name pattern, after the `reified`, `in` or `out` it has to carry,
     * and a bound after `:` that one of its bounds (after `:` or in a `where` clause) has to match. `"T"` matches `reified T`
     * and `T : Any` too, as what is not written is not asked about; `.typeParameters()` asks for none. A line without
     * `.typeParameters(...)` asks nothing about them.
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
     * Requires a KDoc (`/** ... */`) on the declaration. A line without `.kdoc()` asks nothing about it.
     *
     * ## Example 1: documented declarations
     * ```kt
     * allow(public, `fun`, "*")(anyArgs()).kdoc()
     * ```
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

/**
 * A property line just written, which the calls chained after it change.
 *
 * ## Example 1: a property that may be there, and a prohibited one
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *     allow(`class`, fileName) {
 *         allow(`val`, "isLoading").type("Boolean")
 *         not.allow(public, `var`, "*")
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
     * ## Example 1: no public mutable property but one
     * ```kt
     * not.allow(public, `var`, "*").except("isEnabled")
     * ```
     *
     * @throws KatachiKtFileContentLineException on a line that does not start with `not.`, or when
     *   no name is given.
     */
    public fun except(vararg names: String): PropertyLine {
        line.addExcept(names.toList())
        return this
    }

    /**
     * Requires exactly these context parameters, in order, each written `"name: Type"` as with the parameters: the
     * declaration `context(logger: Logger) val tag: String` matches `.context("logger: Logger")`, and `.context()` asks
     * for none. A context receiver (`context(Logger)`) is named `_`, so `"_: Logger"` matches it. A line without
     * `.context(...)` asks nothing about them.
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
     * Requires exactly these type parameters, in order: a name pattern, after the `reified`, `in` or `out` it has to carry,
     * and a bound after `:` that one of its bounds (after `:` or in a `where` clause) has to match. `"T"` matches `reified T`
     * and `T : Any` too, as what is not written is not asked about; `.typeParameters()` asks for none. A line without
     * `.typeParameters(...)` asks nothing about them.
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
     * ## Example 1: a var with a custom setter
     * ```kt
     * allow(`var`, "text").type("String").setter()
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
     * ## Example 1: state only the class itself changes
     * ```kt
     * allow(`var`, "*").setter(private)
     * ```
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
     * Requires a KDoc (`/** ... */`) on the declaration. A line without `.kdoc()` asks nothing about it.
     *
     * ## Example 1: documented declarations
     * ```kt
     * allow(public, `val`, "*").kdoc()
     * ```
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

/**
 * What `anyArgs()` returns: "any parameters", written where a function line's parameters go.
 *
 * ## Example 1: any parameters
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *     allow(`fun`, "on*")(anyArgs())
 * }
 * ```
 */
@ExperimentalKatachiApi
public class AnyArgs internal constructor() {
    /** `anyArgs()`. */
    override fun toString(): String = "anyArgs()"
}

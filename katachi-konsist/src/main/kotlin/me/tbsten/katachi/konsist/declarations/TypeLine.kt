package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.DeclarationLineBuilder
import me.tbsten.katachi.konsist.declarations.internal.writeKDoc
import me.tbsten.katachi.konsist.declarations.internal.writePrimaryConstructor
import me.tbsten.katachi.konsist.declarations.internal.writeTypeParameters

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
     * ## Example 1: a value class around one string, and classes only their factory creates
     * The `val value` is a member too, so the line allows it in its `{ }`: this call only checks the parameters.
     * ```kt
     * allow(value, `class`, "*Id") { allow(`val`, "value") }.primaryConstructor("val value: String")
     * allow(`class`, "*Session").primaryConstructor(private, "config: Config")
     * allow(`class`, "*Factory").primaryConstructor(private, anyArgs())  // whatever the parameters are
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
     * ## Example 1: lines with `.count(...)`, and two without it for comparison
     * ```kt
     * allow(`fun`, "*")().count(2..10)                             // two to ten functions
     * required(`class`, "*Screen").count(1..1)                     // exactly one, which required(...) asks for at least once
     * allow(`class`, "Host") { allow(`fun`, "on*")().count(0..3) }  // none to three listeners in a class body
     * allow(`fun`, "*")()                                          // any number of them, including none
     * required(`fun`, "*")()                                       // one or more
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
     * ## Example 1: a bound on one side or both
     * ```kt
     * allow(`class`, "*").count(max = 1)                                        // at most one class
     * allow(const, `val`, "*").count(min = 3)                                   // at least three constants
     * required(`class`, "*Action").count(min = 1, max = 4)                      // one to four
     * allow(`class`, "User") { allow(constructor)("id: String").count(max = 2) } // at most two secondary constructors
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

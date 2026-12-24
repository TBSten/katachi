package me.tbsten.katachi.kotlin.engine.internal

import me.tbsten.katachi.InternalKatachiApi

/**
 * What a declaration is, by its keyword. `val` and `var` are told apart; a companion is an [Object].
 *
 * ## Example 1: the kinds of one class
 * ```kt
 * // class User(val id: Int) { init { } constructor() : this(0) }
 * listOf(KotlinDeclarationKind.Class, KotlinDeclarationKind.Val, KotlinDeclarationKind.Init, KotlinDeclarationKind.Constructor)
 * ```
 */
@InternalKatachiApi
public enum class KotlinDeclarationKind {
    Class,
    Interface,
    Object,
    Function,
    Val,
    Var,
    TypeAlias,
    EnumEntry,

    /** A secondary constructor; the primary one is [KotlinDeclarationFacts.primaryConstructor] of its class. */
    Constructor,
    Init,
}

/**
 * How a function's body is written.
 *
 * ## Example 1: one of each
 * ```kt
 * // fun a() = 1          -> Expression
 * // fun b() { }          -> Block
 * // abstract fun c()     -> None
 * ```
 */
@InternalKatachiApi
public enum class KotlinBodyKind {
    Expression,
    Block,
    None,
}

/**
 * One declaration and, for a type, the declarations written directly in it.
 *
 * ## Example 1: a function
 * ```kt
 * // suspend fun <T : Any> Repository<T>.load(id: Int): T?
 * declaration.kind                  // Function
 * declaration.modifiers             // ["suspend"]
 * declaration.receiverType?.text    // "Repository<T>"
 * declaration.type?.text            // "T?"
 * ```
 *
 * @property name without backticks; `Companion` for an unnamed companion, and the keyword for a constructor or an `init`.
 * @property line 1-based, of the first annotation, modifier or keyword: a KDoc or a comment above does not count.
 * @property modifiers the modifier keywords written, in order (`fun` of a `fun interface` included).
 * @property type of a property, of a type alias, or the return type of a function; `null` when not written.
 * @property parameters of a function or a secondary constructor; `null` for anything else.
 * @property body of a function; `null` for anything else.
 * @property property of a property; `null` for anything else.
 * @property primaryConstructor of a class, written or not; `null` for anything else.
 * @property inPrimaryConstructor whether this property is a `val` or `var` parameter of the primary constructor.
 * @property members of a class, interface or object; `null` for anything else.
 */
@InternalKatachiApi
public class KotlinDeclarationFacts(
    public val kind: KotlinDeclarationKind,
    public val name: String,
    public val line: Int,
    public val modifiers: List<String>,
    public val annotations: List<KotlinAnnotationFacts>,
    public val hasKDoc: Boolean,
    public val contextParameters: List<KotlinParameterFacts>,
    public val typeParameters: List<KotlinTypeParameterFacts>,
    public val receiverType: KotlinTypeFacts?,
    public val type: KotlinTypeFacts?,
    public val supertypes: List<KotlinTypeFacts>,
    public val parameters: List<KotlinParameterFacts>?,
    public val body: KotlinBodyKind?,
    public val property: KotlinPropertyFacts?,
    public val primaryConstructor: KotlinConstructorFacts?,
    public val inPrimaryConstructor: Boolean,
    public val members: List<KotlinDeclarationFacts>?,
)

/**
 * One parameter of a function, a constructor or a `context(...)`.
 *
 * ## Example 1: a constructor property with a default
 * ```kt
 * // class User(private val name: String = "")
 * KotlinParameterFacts(name = "name", type = KotlinTypeFacts("String", null), valOrVar = "val", modifiers = listOf("private"), defaultValue = "\"\"")
 * ```
 *
 * @property name without backticks; `_` for a context receiver, which has none.
 * @property type `null` only where the source writes none, which a parser recovering from an error can meet.
 * @property valOrVar `val` or `var` when the parameter is written with one.
 * @property defaultValue as written after `=`, or `null`.
 */
@InternalKatachiApi
public class KotlinParameterFacts(
    public val name: String,
    public val type: KotlinTypeFacts?,
    public val valOrVar: String?,
    public val modifiers: List<String>,
    public val defaultValue: String?,
)

/**
 * One type parameter.
 *
 * ## Example 1: a bound written twice
 * ```kt
 * // fun <reified T : Any> f() where T : Comparable<T>
 * typeParameter.modifiers            // ["reified"]
 * typeParameter.bounds.map { it.text } // ["Any", "Comparable<T>"]
 * ```
 *
 * @property modifiers of `reified`, `in` and `out`, those written.
 * @property bounds after its `:`, then those of a `where` clause.
 */
@InternalKatachiApi
public class KotlinTypeParameterFacts(
    public val name: String,
    public val modifiers: List<String>,
    public val bounds: List<KotlinTypeFacts>,
)

/**
 * The accessors, delegate and backing field of a property.
 *
 * ## Example 1: a private setter
 * ```kt
 * // var count: Int = 0
 * //     private set
 * property.hasSetter          // true
 * property.setterModifiers    // ["private"]
 * ```
 *
 * @property delegate the expression after `by`, as written; `null` without one.
 * @property backingFieldType of an explicit `field: Type = ...`; `null` when it writes no type or there is none.
 */
@InternalKatachiApi
public class KotlinPropertyFacts(
    public val hasGetter: Boolean,
    public val hasSetter: Boolean,
    public val setterModifiers: List<String>,
    public val delegate: String?,
    public val hasBackingField: Boolean,
    public val backingFieldType: KotlinTypeFacts?,
)

/**
 * A primary constructor.
 *
 * ## Example 1: a class that writes none
 * ```kt
 * // class User
 * KotlinConstructorFacts(isWritten = false, modifiers = emptyList(), annotations = emptyList(), parameters = emptyList())
 * ```
 *
 * @property isWritten `false` for the constructor a class has without writing one.
 */
@InternalKatachiApi
public class KotlinConstructorFacts(
    public val isWritten: Boolean,
    public val modifiers: List<String>,
    public val annotations: List<KotlinAnnotationFacts>,
    public val parameters: List<KotlinParameterFacts>,
)

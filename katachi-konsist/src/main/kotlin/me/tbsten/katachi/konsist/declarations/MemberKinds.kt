package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.DeclarationKindName
import me.tbsten.katachi.konsist.declarations.internal.VocabularyWord

/**
 * `entry`: the entries of an enum class, written in its `{ }`.
 *
 * ## Example 1: any entry
 * ```kt
 * allow(enum, `class`, "Color") { allow(entry, "*") }
 * ```
 */
@ExperimentalKatachiApi
public class EntryKind internal constructor(
    internal val word: VocabularyWord,
) {
    /** `entry`. */
    override fun toString(): String = DeclarationKindName.EnumEntry.keyword
}

/**
 * `constructor`: the secondary constructors of a class, written in its `{ }`.
 *
 * ## Example 1: a private constructor taking a token
 * ```kt
 * allow(`class`, "Session") { allow(private, constructor)("token: String") }
 * ```
 */
@ExperimentalKatachiApi
public class ConstructorKind internal constructor(
    internal val word: VocabularyWord,
) {
    /** `constructor`. */
    override fun toString(): String = DeclarationKindName.Constructor.keyword
}

/**
 * `init`: the `init { }` blocks of a class, written in its `{ }`.
 *
 * ## Example 1: allow init blocks
 * ```kt
 * allow(`class`, "Session") { allow(init) }
 * ```
 */
@ExperimentalKatachiApi
public class InitKind internal constructor(
    internal val word: VocabularyWord,
) {
    /** `init`. */
    override fun toString(): String = DeclarationKindName.Init.keyword
}

/**
 * The words of what only a class body holds: enum entries, secondary constructors and `init` blocks. Like any other
 * member, one no line allows is not allowed, and `allow(anythingElse)` allows them too.
 *
 * ## Example 1: an enum class with its entries, and a class with a private secondary constructor
 * ```kt
 * ktFileContent {
 *     `package`("com.example.**")
 *     allow(enum, `class`, "*Color") {
 *         allow(entry, "*")
 *     }
 *     allow(`class`, "Session") {
 *         allow(private, constructor)("token: String")
 *         allow(init)
 *     }
 * }
 * ```
 */
@ExperimentalKatachiApi
public sealed interface MemberVocabulary {
    /** An enum entry: `allow(entry, "RED")`. */
    public val entry: EntryKind

    /** A secondary constructor: `allow(private, constructor)("token: String")`. The primary one is asked with `.primaryConstructor(...)`. */
    public val constructor: ConstructorKind

    /** An `init { }` block: `allow(init)`. */
    public val init: InitKind
}

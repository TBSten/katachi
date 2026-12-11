package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.DeclarationKindName
import me.tbsten.katachi.konsist.declarations.internal.requiredWriter

/**
 * The `required` lines of enum entries, secondary constructors and `init` blocks, in a class body: a declaration the
 * line matches has to be there, and is allowed.
 *
 * ## Example 1: an enum class that has to have an UNKNOWN entry
 * ```kt
 * allow(enum, `class`, "*Type") {
 *     required(entry, "UNKNOWN")
 *     allow(entry, "*")
 * }
 * ```
 */
@ExperimentalKatachiApi
public sealed interface MemberRequired : EnumEntryRequired, ConstructorRequired {
    /** Requires an `init { }` block. */
    public fun required(kind: InitKind): InitLine = InitLine(requiredWriter.member(emptyList(), kind.word, DeclarationKindName.Init, "*"))
}

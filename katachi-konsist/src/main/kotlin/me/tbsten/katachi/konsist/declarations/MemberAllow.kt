package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.DeclarationKindName
import me.tbsten.katachi.konsist.declarations.internal.allowWriter

/**
 * The `allow` lines of enum entries, secondary constructors and `init` blocks, in a class body.
 *
 * ## Example 1: the entries listed by name
 * ```kt
 * allow(enum, `class`, "Color") { allow(entry, "{RED,GREEN,BLUE}") }
 * ```
 */
@ExperimentalKatachiApi
public sealed interface MemberAllow : EnumEntryAllow, ConstructorAllow {
    /** Allows `init { }` blocks. */
    public fun allow(kind: InitKind): InitLine = InitLine(allowWriter.member(emptyList(), kind.word, DeclarationKindName.Init, "*"))
}

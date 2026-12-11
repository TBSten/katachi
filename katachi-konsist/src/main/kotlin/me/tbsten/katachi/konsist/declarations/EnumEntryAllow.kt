package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.DeclarationKindName
import me.tbsten.katachi.konsist.declarations.internal.allowWriter

/**
 * The `allow(...)` lines of the entries of an enum class, written in its `{ }`. An enum entry carries only
 * annotations.
 *
 * ## Errors
 *
 * Every `allow(...)` here throws:
 *
 * - [KatachiKtFileContentPatternException] when `name` is not a pattern katachi reads.
 * - [KatachiKtFileContentModifierException] when a modifier is given, which an enum entry never carries.
 *
 * ## Example 1: the entries listed by name
 * ```kt
 * allow(enum, `class`, "Color") { allow(entry, "{RED,GREEN,BLUE}") }
 * ```
 */
@ExperimentalKatachiApi
public sealed interface EnumEntryAllow {
    /** Allows the enum entries whose names match [name]. */
    public fun allow(kind: EntryKind, name: String): EntryLine =
        EntryLine(allowWriter.member(emptyList(), kind.word, DeclarationKindName.EnumEntry, name))

    /** Allows the enum entries whose names match [name], with [modifier1] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun allow(
        modifier1: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(allowWriter.member(listOf(modifier1), kind.word, DeclarationKindName.EnumEntry, name))

    /** Allows the enum entries whose names match [name], with [modifier1] and [modifier2] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(allowWriter.member(listOf(modifier1, modifier2), kind.word, DeclarationKindName.EnumEntry, name))

    /** Allows the enum entries whose names match [name], with [modifier1] to [modifier3] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(allowWriter.member(listOf(modifier1, modifier2, modifier3), kind.word, DeclarationKindName.EnumEntry, name))

    /** Allows the enum entries whose names match [name], with [modifier1] to [modifier4] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4), kind.word, DeclarationKindName.EnumEntry, name))

    /** Allows the enum entries whose names match [name], with [modifier1] to [modifier5] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5), kind.word, DeclarationKindName.EnumEntry, name))

    /** Allows the enum entries whose names match [name], with [modifier1] to [modifier6] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6), kind.word, DeclarationKindName.EnumEntry, name))

    /** Allows the enum entries whose names match [name], with [modifier1] to [modifier7] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7), kind.word, DeclarationKindName.EnumEntry, name))

    /** Allows the enum entries whose names match [name], with [modifier1] to [modifier8] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        modifier8: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8), kind.word, DeclarationKindName.EnumEntry, name))

    /** Allows the enum entries whose names match [name], with [modifier1] to [modifier9] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        modifier8: Modifiers,
        modifier9: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9), kind.word, DeclarationKindName.EnumEntry, name))

    /** Allows the enum entries whose names match [name], with [modifier1] to [modifier10] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun allow(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        modifier8: Modifiers,
        modifier9: Modifiers,
        modifier10: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(allowWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9, modifier10), kind.word, DeclarationKindName.EnumEntry, name))
}

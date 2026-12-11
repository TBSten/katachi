package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.DeclarationKindName
import me.tbsten.katachi.konsist.declarations.internal.requiredWriter

/**
 * The `required(...)` lines of the entries of an enum class: an entry the line matches has to be there, and
 * is allowed. An enum entry carries only annotations.
 *
 * ## Errors
 *
 * Every `required(...)` here throws:
 *
 * - [KatachiKtFileContentPatternException] when `name` is not a pattern katachi reads.
 * - [KatachiKtFileContentModifierException] when a modifier is given, which an enum entry never carries.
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
public sealed interface EnumEntryRequired {
    /** Requires an enum entry whose name matches [name]. */
    public fun required(kind: EntryKind, name: String): EntryLine =
        EntryLine(requiredWriter.member(emptyList(), kind.word, DeclarationKindName.EnumEntry, name))

    /** Requires an enum entry whose name matches [name], with [modifier1] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun required(
        modifier1: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(requiredWriter.member(listOf(modifier1), kind.word, DeclarationKindName.EnumEntry, name))

    /** Requires an enum entry whose name matches [name], with [modifier1] and [modifier2] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(requiredWriter.member(listOf(modifier1, modifier2), kind.word, DeclarationKindName.EnumEntry, name))

    /** Requires an enum entry whose name matches [name], with [modifier1] to [modifier3] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3), kind.word, DeclarationKindName.EnumEntry, name))

    /** Requires an enum entry whose name matches [name], with [modifier1] to [modifier4] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4), kind.word, DeclarationKindName.EnumEntry, name))

    /** Requires an enum entry whose name matches [name], with [modifier1] to [modifier5] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5), kind.word, DeclarationKindName.EnumEntry, name))

    /** Requires an enum entry whose name matches [name], with [modifier1] to [modifier6] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6), kind.word, DeclarationKindName.EnumEntry, name))

    /** Requires an enum entry whose name matches [name], with [modifier1] to [modifier7] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun required(
        modifier1: Modifiers,
        modifier2: Modifiers,
        modifier3: Modifiers,
        modifier4: Modifiers,
        modifier5: Modifiers,
        modifier6: Modifiers,
        modifier7: Modifiers,
        kind: EntryKind,
        name: String,
    ): EntryLine = EntryLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7), kind.word, DeclarationKindName.EnumEntry, name))

    /** Requires an enum entry whose name matches [name], with [modifier1] to [modifier8] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun required(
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
    ): EntryLine = EntryLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8), kind.word, DeclarationKindName.EnumEntry, name))

    /** Requires an enum entry whose name matches [name], with [modifier1] to [modifier9] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun required(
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
    ): EntryLine = EntryLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9), kind.word, DeclarationKindName.EnumEntry, name))

    /** Requires an enum entry whose name matches [name], with [modifier1] to [modifier10] in front. An enum entry carries only annotations, such as `annotated("Deprecated")`. */
    public fun required(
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
    ): EntryLine = EntryLine(requiredWriter.member(listOf(modifier1, modifier2, modifier3, modifier4, modifier5, modifier6, modifier7, modifier8, modifier9, modifier10), kind.word, DeclarationKindName.EnumEntry, name))
}

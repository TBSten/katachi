package me.tbsten.katachi.konsist

import com.lemonappdev.konsist.api.provider.KoBaseProvider
import com.lemonappdev.konsist.api.verify.KoAssertScope
import com.lemonappdev.konsist.api.verify.KoRule

/**
 * Konsist's twelve assertions (`assertTrue`, `assertFalse`, `assertNull`, `assertEmpty` and the rest), shadowed in a
 * `konsist { }` block as compile errors: a query there ends with [KonsistScope.must], [KonsistScope.mustNot] or
 * [KonsistScope.mustBeEmpty] instead, so that katachi sees which declarations were rejected.
 *
 * ## Example 1: the shadowed spellings and the ones to write
 * ```kt
 * konsist {
 *     // classes().assertTrue { it.hasInternalModifier }  // compile error
 *     classes().must { it.hasInternalModifier }
 *
 *     // A KoRule's reason and howToFix are arguments of must.
 *     // classes().assertTrue(rule = KoRule(id, title, reason, howToFix = fix)) { it.hasInternalModifier }  // compile error
 *     classes().must(reason, howToFix = listOf(fix)) { it.hasInternalModifier }
 * }
 * ```
 */
public interface KonsistAssertionShadows {
    // Shadows must match `com.lemonappdev.konsist.api.verify` signature by signature, one per
    // receiver spelling, or a call resolves back to Konsist. Bodies are concrete and throw so
    // implementations need not override deprecated members and suppressed calls fail loudly.

    /**
     * Konsist's own assertion over a list. Not usable here.
     *
     * It throws on the first rejection and describes it in prose, so katachi could not say
     * which declarations were rejected — and the first line of a report block is a path a
     * reader can open.
     */
    @Deprecated(
        "katachi cannot see which declarations assertTrue rejected. Use must / mustNot / mustBeEmpty.",
        ReplaceWith("must(function)"),
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> List<E?>.assertTrue(
        strict: Boolean = false,
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
        function: KoAssertScope.(E) -> Boolean?,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertTrue", cause = null)

    /** Konsist's own assertion over a list. Not usable here — see [assertTrue]. */
    @Deprecated(
        "katachi cannot see which declarations assertFalse rejected. Use must / mustNot / mustBeEmpty.",
        ReplaceWith("mustNot(function)"),
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> List<E?>.assertFalse(
        strict: Boolean = false,
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
        function: KoAssertScope.(E) -> Boolean?,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertFalse", cause = null)

    /** Konsist's own assertion over a single declaration. Not usable here — see [assertTrue]. */
    @Deprecated(
        "katachi cannot see which declaration assertTrue rejected. Use must / mustNot / mustBeEmpty.",
        ReplaceWith("listOfNotNull(this).must(function)"),
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> E?.assertTrue(
        strict: Boolean = false,
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
        function: KoAssertScope.(E) -> Boolean?,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertTrue", cause = null)

    /** Konsist's own assertion over a single declaration. Not usable here — see [assertTrue]. */
    @Deprecated(
        "katachi cannot see which declaration assertFalse rejected. Use must / mustNot / mustBeEmpty.",
        ReplaceWith("listOfNotNull(this).mustNot(function)"),
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> E?.assertFalse(
        strict: Boolean = false,
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
        function: KoAssertScope.(E) -> Boolean?,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertFalse", cause = null)

    /** Konsist's own assertion over a sequence. Not usable here — see [assertTrue], and end the query with `.toList()`. */
    @Deprecated(
        "katachi cannot see which declarations assertTrue rejected. Use toList() then must / mustNot.",
        ReplaceWith("toList().must(function)"),
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> Sequence<E?>.assertTrue(
        strict: Boolean = false,
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
        function: KoAssertScope.(E) -> Boolean?,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertTrue", cause = null)

    /** Konsist's own assertion over a sequence. Not usable here — see [assertTrue]. */
    @Deprecated(
        "katachi cannot see which declarations assertFalse rejected. Use toList() then must / mustNot.",
        ReplaceWith("toList().mustNot(function)"),
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> Sequence<E?>.assertFalse(
        strict: Boolean = false,
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
        function: KoAssertScope.(E) -> Boolean?,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertFalse", cause = null)

    /** Konsist's own null assertion. Not usable here — see [assertTrue]. */
    @Deprecated(
        "katachi cannot report an assertion that names no declaration. Use mustBeEmpty.",
        ReplaceWith("listOfNotNull(this).mustBeEmpty()"),
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> E?.assertNull(
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertNull", cause = null)

    /**
     * Konsist's own not-null assertion. Not usable here — see [assertTrue].
     *
     * katachi has no word for "there must be at least one of these": a report block names
     * something that exists and is wrong, and an absence has no path to name. Declare the file
     * in `layout { }` instead, which is what makes a missing file a `[MissingFile]` block.
     */
    @Deprecated(
        "katachi reports things that exist and are wrong. Declare the file in layout { } instead.",
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> E?.assertNotNull(
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertNotNull", cause = null)

    /** Konsist's own emptiness assertion over a list. Not usable here — see [assertTrue]. */
    @Deprecated(
        "katachi cannot see which declarations assertEmpty rejected. Use mustBeEmpty.",
        ReplaceWith("mustBeEmpty()"),
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> List<E?>.assertEmpty(
        strict: Boolean = false,
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertEmpty", cause = null)

    /** Konsist's own non-emptiness assertion over a list. Not usable here — see [assertNotNull]. */
    @Deprecated(
        "katachi reports things that exist and are wrong. Declare the file in layout { } instead.",
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> List<E?>.assertNotEmpty(
        strict: Boolean = false,
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertNotEmpty", cause = null)

    /** Konsist's own emptiness assertion over a sequence. Not usable here — see [assertTrue]. */
    @Deprecated(
        "katachi cannot see which declarations assertEmpty rejected. Use toList() then mustBeEmpty.",
        ReplaceWith("toList().mustBeEmpty()"),
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> Sequence<E?>.assertEmpty(
        strict: Boolean = false,
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertEmpty", cause = null)

    /** Konsist's own non-emptiness assertion over a sequence. Not usable here — see [assertNotNull]. */
    @Deprecated(
        "katachi reports things that exist and are wrong. Declare the file in layout { } instead.",
        level = DeprecationLevel.ERROR,
    )
    public fun <E : KoBaseProvider> Sequence<E?>.assertNotEmpty(
        strict: Boolean = false,
        additionalMessage: String? = null,
        testName: String? = null,
        rule: KoRule? = null,
    ): Nothing = throw KatachiKonsistDirectAssertionException(spelling = "assertNotEmpty", cause = null)
}

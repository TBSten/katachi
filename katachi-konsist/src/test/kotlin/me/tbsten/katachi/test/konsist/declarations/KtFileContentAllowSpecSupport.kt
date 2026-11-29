package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentModifierException
import me.tbsten.katachi.konsist.declarations.KtFileContentScope

/**
 * `allow(modifiers..., kind, name, ...)`: every overload -- none to ten modifiers, for each of the
 * kinds, a fun interface and `anythingElse` -- writes the line the values passed to it make.
 */

/** How the dump prints the nine annotations that, with one modifier, make the ten values the longest overloads take. */
internal const val NINE_ANNOTATIONS: String = "@A1 @A2 @A3 @A4 @A5 @A6 @A7 @A8 @A9"

internal fun ktFileContentAllowModifierErrorOf(block: KtFileContentScope.() -> Unit): KatachiKtFileContentModifierException =
    shouldThrow<KatachiKtFileContentModifierException> { rulesOf(block = block) }

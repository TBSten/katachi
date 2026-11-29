@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KtFileContentScope

/**
 * A value of the vocabulary written on a line of its own and never passed to `allow(...)`: a
 * modifier, `annotated(...)`, a kind or `anythingElse`. `annotated("Inject")` alone does not apply
 * to the next line, so it is refused instead of being ignored.
 */
internal fun danglingOf(block: KtFileContentScope.() -> Unit): KatachiKtFileContentLineException =
    shouldThrow<KatachiKtFileContentLineException> { rulesOf(block = block) }

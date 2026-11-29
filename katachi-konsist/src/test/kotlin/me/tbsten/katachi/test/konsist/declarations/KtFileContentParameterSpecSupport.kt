@file:Suppress("DEPRECATION")
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KtFileContentScope

/** The parameters of a `fun` line, written `"name: Type"`: how they match, what refuses them, how they are shown. */

internal fun ktFileContentParameterKt(body: String): String = "package com.example\n\n" + body.trimIndent() + "\n"

internal fun ktFileContentParameterLineErrorOf(block: KtFileContentScope.() -> Unit): KatachiKtFileContentLineException =
    shouldThrow<KatachiKtFileContentLineException> { rulesOf(block = block) }

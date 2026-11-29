@file:Suppress("DEPRECATION")
@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.declarations.KtFileContentScope
import me.tbsten.katachi.konsist.declarations.internal.failuresOf
import me.tbsten.katachi.konsist.declarations.internal.judgeKtFile

/** [body] as a file of package `com.example`: its first line is line 3. */
internal fun ktFileContentRequiredKt(body: String): String = "package com.example\n\n" + body.trimIndent() + "\n"

/** The fixes [block] gives to the failures of [source], one list per failure, in the order the report lists them. */
internal fun fixesOf(source: String, block: KtFileContentScope.() -> Unit): List<List<String>> {
    val rules = rulesOf(fileName = "Sample", block = block)
    return failuresOf(judgeKtFile(factsOf(source), rules), SAMPLE_PATH, rules).map { failure -> failure.howToFix.map { it.text } }
}

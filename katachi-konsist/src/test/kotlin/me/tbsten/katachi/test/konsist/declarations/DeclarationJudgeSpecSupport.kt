@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.failuresOf
import me.tbsten.katachi.konsist.declarations.internal.judgeKtFile

/**
 * The judging of declarations and members (impl-spec 8.1): one source judged against one block,
 * each failure written as `<declaration> (line <n>) | <label>: <text> | ...`.
 */

/** [body] as a file of package `com.example`: its first line is line 3. */
internal fun declarationJudgeKt(body: String): String = "package com.example\n\n" + body.trimIndent() + "\n"

/** The fixes [block] gives to the failures of [source], in the order the report lists them. */
internal fun declarationJudgeFixesOf(source: String, block: me.tbsten.katachi.konsist.declarations.KtFileContentScope.() -> Unit): List<List<String>> {
    val rules = rulesOf(fileName = "Sample", block = block)
    return failuresOf(judgeKtFile(factsOf(source), rules), SAMPLE_PATH, rules).map { failure -> failure.howToFix.map { it.text } }
}

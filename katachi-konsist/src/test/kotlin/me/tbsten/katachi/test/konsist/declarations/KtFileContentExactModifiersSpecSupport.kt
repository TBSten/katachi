@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.declarations.KtFileContentScope
import me.tbsten.katachi.konsist.declarations.internal.failuresOf
import me.tbsten.katachi.konsist.declarations.internal.judgeKtFile

/**
 * A declaration line matches the modifiers of the Kotlin source exactly: a modifier the line does
 * not write may not be on the declaration, unless the line makes it `.optional()`. `public` and
 * `final` count as written. Annotations, `allow(..., anythingElse)` and `not.allow(...)` keep
 * asking only for what they write.
 */

/** [body] as a file of package `com.example`: its first line is line 3. */
internal fun ktFileContentExactModifiersKt(body: String): String = "package com.example\n\n" + body.trimIndent() + "\n"

/** The fixes [block] gives to the failures of [source], in the order the report lists them. */
internal fun ktFileContentExactModifiersFixesOf(source: String, block: KtFileContentScope.() -> Unit): List<List<String>> {
    val rules = rulesOf(fileName = "Sample", block = block)
    return failuresOf(judgeKtFile(factsOf(source), rules), SAMPLE_PATH, rules).map { failure ->
        failure.howToFix.map { fix -> (listOf(fix.text) + fix.code).joinToString(" ") }
    }
}

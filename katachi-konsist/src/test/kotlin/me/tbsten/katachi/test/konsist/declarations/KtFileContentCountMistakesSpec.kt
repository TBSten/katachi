@file:Suppress("DEPRECATION")
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem
import me.tbsten.katachi.konsist.declarations.KtFileContentScope
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** [body] as a file of package `com.example`: its first line is line 3. */
private fun kt(body: String): String = "package com.example\n\n" + body.trimIndent() + "\n"

private fun functions(count: Int): String = (1..count).joinToString("\n") { "fun f$it() {}" }

private fun countErrorOf(block: KtFileContentScope.() -> Unit): KatachiKtFileContentLineException =
    shouldThrow<KatachiKtFileContentLineException> { rulesOf(block = block) }

/** How users write counts (2 to 10 functions, one class), and the mistakes the definition refuses. */
class KtFileContentCountMistakesSpec : FreeSpec({
    "利用者の書き方: 関数は 2〜10 個、クラスは 1 つだけ" {
        val violations = ktFileContentRun(
            "util/OneFun.kt" to "package com.example\n\nfun only() {}\n",
            "util/Many.kt" to "package com.example\n\n" + functions(3) + "\nclass A\nclass B\n",
            paths = { "util" / "*".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                allow(`fun`, "*")().count(2..10)
                allow(`class`, "*").count(max = 1)
            }
        }

        violations.unsatisfiedLines() shouldBe listOf(
            "util/Many.kt: * (line 7) | Too many: class *.count(max = 1) | Count: 2 found, at most 1 allowed | Found: A (line 6), B (line 7)",
            "util/OneFun.kt: * | Missing: fun *().count(2..10) | Count: 1 found, at least 2 expected",
        )
    }

    "書き間違い" - {
        "範囲も下限も上限も無い count は CountWithoutBounds" {
            countErrorOf { allow(`class`, "A").count() }.let {
                it.problem shouldBe KtFileContentLineProblem.CountWithoutBounds
                it.line shouldBe "class A"
            }
        }

        "空の範囲・負の下限・1 未満の上限・下限が上限より大きいのは CountOutOfRange" {
            countErrorOf { allow(`class`, "A").count(5..2) }.problem shouldBe KtFileContentLineProblem.CountOutOfRange
            countErrorOf { allow(`class`, "A").count(min = -1) }.problem shouldBe KtFileContentLineProblem.CountOutOfRange
            countErrorOf { allow(`class`, "A").count(max = 0) }.problem shouldBe KtFileContentLineProblem.CountOutOfRange
            countErrorOf { allow(`class`, "A").count(0..0) }.problem shouldBe KtFileContentLineProblem.CountOutOfRange
            countErrorOf { allow(`class`, "A").count(min = 4, max = 3) }.problem shouldBe KtFileContentLineProblem.CountOutOfRange
        }

        "文面は、何を書いたかと直し方を言う" {
            countErrorOf { allow(`class`, "A").count(5..2) }.let {
                it.message shouldBe """
                    Line "class A" at ${it.declaredAt} writes 5..2, which no number of declarations satisfies.
                    A count has a minimum of zero or more and a maximum of one or more that is not below the minimum.
                    Write a range such as .count(2..10); to allow none, remove the line or prohibit the declaration with not.allow(...).
                """.trimIndent()
            }
        }

        "not. の行の count は CountOnProhibited" {
            countErrorOf { not.allow(`class`, "A").count(max = 1) }.let {
                it.problem shouldBe KtFileContentLineProblem.CountOnProhibited
                it.line shouldBe "not class A"
            }
        }

        "count を 2 回書くと DetailWrittenTwice" {
            countErrorOf { allow(`class`, "A").count(max = 3).count(min = 1) }.let {
                it.problem shouldBe KtFileContentLineProblem.DetailWrittenTwice
                it.parameter shouldBe "count"
            }
        }
    }
})

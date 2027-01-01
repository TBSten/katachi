package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem
import me.tbsten.katachi.konsist.declarations.KtFileContentScope
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** [body] as a file of package `com.example`: its first line is line 3. */
private fun kt(body: String): String = "package com.example\n\n" + body.trimIndent() + "\n"

private fun countErrorOf(block: KtFileContentScope.() -> Unit): KatachiKtFileContentLineException =
    shouldThrow<KatachiKtFileContentLineException> { rulesOf(block = block) }

/** `.count(...)` on an `allow(..., anythingElse)` line: how many declarations no other line matches. */
class KtFileContentAnythingElseCountSpec : FreeSpec({
    "書き方" - {
        "範囲、min、max のどれでも、ファイル直下でもクラスの本体でも書ける" {
            dumpOf {
                allow(`class`, "Host") { allow(private, anythingElse).count(max = 3) }
                allow(private, anythingElse).count(0..10)
                allow(internal, anythingElse).count(min = 1, max = 4)
                allow(anythingElse).count(min = 2)
            } shouldBe """
                optional class{} Host
                  members:
                    anythingElse {private} count=.count(max = 3)
                anythingElse {private} count=.count(0..10)
                anythingElse {internal} count=.count(min = 1, max = 4)
                anythingElse {} count=.count(min = 2)
            """.trimIndent()
        }

        "書いた行は、書いたとおりに文字にできる" {
            var written = ""
            rulesOf { written = allow(private, anythingElse).count(0..10).toString() }
            written shouldBe "private (anything).count(0..10)"
        }
    }

    "判定" - {
        "種類を問わず合計で数え、上限を超えたら多すぎる" {
            val block: KtFileContentScope.() -> Unit = {
                `package`("**")
                allow(private, anythingElse).count(0..2)
            }
            judged(kt("private suspend fun a() {}\nprivate val b = 1"), block = block).shouldBeEmpty()
            judged(kt("private suspend fun a() {}\nprivate val b = 1\nprivate class C"), block = block) shouldBe listOf(
                "private (anything) (line 5) | Too many: private (anything).count(0..2) | Count: 3 found, at most 2 allowed | " +
                    "Found: a (line 3), b (line 4), C (line 5)",
            )
        }

        "ほかの行が許可した宣言と、禁止の行に当たる宣言は数えない" {
            judged(kt("private val logger = 1\nprivate fun bad() {}\nprivate fun a() {}"), block = {
                `package`("**")
                allow(private, `val`, "logger")
                not.allow(`fun`, "bad")
                allow(private, anythingElse).count(max = 1)
            }) shouldBe listOf("bad (line 4) | Not allowed: private fun bad() | Prohibited by: not fun bad(...)")
        }

        "下限があれば、残りがその数だけ要る" {
            val block: KtFileContentScope.() -> Unit = {
                `package`("**")
                allow(`class`, "*")
                allow(private, anythingElse).count(min = 1)
            }
            judged(kt("class A"), block = block) shouldBe
                listOf("private (anything) | Missing: private (anything).count(min = 1) | Count: 0 found, at least 1 expected")
            judged(kt("class A\nprivate fun a() {}"), block = block).shouldBeEmpty()
        }

        "1 つの宣言に 2 つの anythingElse の行が当たったら、どちらの数にも数える" {
            judged(kt("private fun a() {}\nprivate fun b() {}"), block = {
                `package`("**")
                allow(private, anythingElse).count(max = 2)
                allow(anythingElse).count(max = 1)
            }) shouldBe listOf(
                "(anything) (line 4) | Too many: (anything).count(max = 1) | Count: 2 found, at most 1 allowed | Found: a (line 3), b (line 4)",
            )
        }

        "クラスの中の行は、そのクラスのメンバだけを数える" {
            val block: KtFileContentScope.() -> Unit = {
                `package`("**")
                allow(`class`, "*") { allow(private, anythingElse).count(max = 1) }
            }
            judged(kt("class A { private val a = 1 }\nclass B { private val b = 1 }"), block = block).shouldBeEmpty()
            judged(kt("class A(private val a: Int) {\n    private fun b() {}\n}"), block = block) shouldBe listOf(
                "A.private (anything) (line 4) | Too many: private (anything).count(max = 1) in class A | " +
                    "Count: 2 found, at most 1 allowed | Found: a (line 3), b (line 4)",
            )
        }

        "残りの数だけで決まる（行で許可した数とは独立）" {
            for (rest in 0..4) for (listed in 0..2) for (min in 0..3) for (max in maxOf(min, 1)..4) {
                val source = (1..rest).map { "private fun rest$it() {}" } + (1..listed).map { "private fun listed$it() {}" } + "class Sample"
                val violations = judged(kt(source.joinToString("\n")), block = {
                    `package`("**")
                    allow(`class`, "Sample")
                    allow(private, `fun`, "listed*")()
                    allow(private, anythingElse).count(min..max)
                })
                withClue("rest=$rest listed=$listed count=$min..$max") { violations.isEmpty() shouldBe (rest in min..max) }
            }
        }
    }

    "直し方" - {
        "多すぎるときは、減らす・専用の行を書く・上限を上げる" {
            val fixes = fixLinesOf(kt("private fun a() {}\nprivate fun b() {}")) {
                `package`("**")
                allow(private, anythingElse).count(max = 1)
            }
            fixes.size shouldBe 3
            fixes shouldContain "private (anything): Remove 1 of them from this file"
            fixes shouldContain
                "private (anything): Or write a line of its own for what belongs here: a declaration another line allows is not counted"
        }

        "「private にする」は、上限に空きがあるときだけ勧める" {
            fun fixes(max: Int) = fixLinesOf(kt("private fun a() {}\nfun stray() {}")) {
                `package`("**")
                allow(private, anythingElse).count(max = max)
            }.filter { "Make it private" in it }

            fixes(max = 2) shouldBe listOf("stray: Make it private: private (anything).count(max = 2) is allowed here")
            fixes(max = 1).shouldBeEmpty()
        }
    }

    "利用者の書き方: 公開は main だけ、private は 2 個まで" {
        ktFileContentRun(
            "util/Ok.kt" to kt("fun main() {}\nprivate val a = 1\nprivate fun b() {}"),
            "util/Over.kt" to kt("fun main() {}\nprivate val a = 1\nprivate fun b() {}\nprivate class C"),
            paths = { "util" / "*".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                required(`fun`, "main")()
                allow(private, anythingElse).count(0..2)
            }
        }.unsatisfiedLines() shouldBe listOf(
            "util/Over.kt: private (anything) (line 6) | Too many: private (anything).count(0..2) | Count: 3 found, at most 2 allowed | " +
                "Found: a (line 4), b (line 5), C (line 6)",
        )
    }

    "書き間違い" - {
        "範囲も下限も上限も無い count は CountWithoutBounds" {
            countErrorOf { allow(private, anythingElse).count() }.let {
                it.problem shouldBe KtFileContentLineProblem.CountWithoutBounds
                it.line shouldBe "private (anything)"
            }
        }

        "空の範囲・負の下限・1 未満の上限は CountOutOfRange" {
            countErrorOf { allow(anythingElse).count(5..2) }.problem shouldBe KtFileContentLineProblem.CountOutOfRange
            countErrorOf { allow(anythingElse).count(min = -1) }.problem shouldBe KtFileContentLineProblem.CountOutOfRange
            countErrorOf { allow(anythingElse).count(0..0) }.problem shouldBe KtFileContentLineProblem.CountOutOfRange
        }

        "count を 2 回書くと DetailWrittenTwice" {
            countErrorOf { allow(anythingElse).count(max = 3).count(min = 1) }.let {
                it.problem shouldBe KtFileContentLineProblem.DetailWrittenTwice
                it.parameter shouldBe "count"
                it.line shouldBe "(anything).count(max = 3)"
            }
        }

        "ブロックが終わったあとの行に足すと OutsideItsBlock" {
            shouldThrow<KatachiKtFileContentLineException> {
                lateinit var late: () -> Unit
                rulesOf {
                    val line = allow(anythingElse)
                    late = { line.count(max = 1) }
                }
                late()
            }.problem shouldBe KtFileContentLineProblem.OutsideItsBlock
        }
    }
})

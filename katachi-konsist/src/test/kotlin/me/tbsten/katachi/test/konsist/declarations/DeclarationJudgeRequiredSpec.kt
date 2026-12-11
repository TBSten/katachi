@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi

/** Judging required lines and what is missing. */
class DeclarationJudgeRequiredSpec : FreeSpec({
    "必須と足りないもの" - {
        "required の行は、当たる宣言が無ければ足りない" {
            judged(declarationJudgeKt("interface Sample")) {
                `package`("**")
                required(`interface`, fileName)
                required(`class`, "Default$fileName").superclass(fileName)
            } shouldBe listOf("DefaultSample | Missing: class DefaultSample : Sample")
        }

        "allow の行は、* の有無にかかわらず当たる宣言が無くてもよい" {
            judged(declarationJudgeKt("interface Sample")) {
                `package`("**")
                required(`interface`, fileName)
                allow(`class`, "Default$fileName")
                allow(`object`, "*Factory")
            }.shouldBeEmpty()
        }

        "名前だけ当たる宣言は 1 件にまとめ、足りないは出さない" {
            judged(declarationJudgeKt("class Sample")) {
                `package`("**")
                required(data, `class`, fileName)
            } shouldBe listOf(
                "Sample (line 3) | Not allowed: class Sample | Expected: data class Sample | Differs in: modifiers (missing: data)",
            )
        }

        "名前は当たるが形が違う宣言が anythingElse で許されたら、足りないに Found を添える" {
            judged(declarationJudgeKt("class Sample {\n    private fun invoke() {}\n}")) {
                `package`("**")
                required(`class`, fileName) {
                    required(override, `fun`, "invoke")
                    allow(private, anythingElse)
                }
            } shouldBe listOf("Sample.invoke | Missing: override fun invoke(...) in class Sample | Found: private fun invoke() (line 4)")
        }

        "メンバの必須は、入れ子のクラスまで見る" {
            judged(declarationJudgeKt("class Sample {\n    class Mode {\n        fun next() {}\n    }\n}")) {
                `package`("**")
                required(`class`, fileName) {
                    required(`class`, "Mode") {
                        required(`fun`, "previous")
                    }
                }
            } shouldBe listOf(
                "Sample.Mode.next (line 5) | Not allowed: fun next() in class Mode",
                "Sample.Mode.previous | Missing: fun previous(...) in class Mode",
            )
        }

        "足りないものは、ファイル直下が先、メンバが後" {
            judged(declarationJudgeKt("class Sample {\n}")) {
                `package`("**")
                required(`class`, fileName) { required(`val`, "state") }
                required(`object`, "Keys")
            } shouldBe listOf(
                "Keys | Missing: object Keys",
                "Sample.state | Missing: val state in class Sample",
            )
        }
    }
})

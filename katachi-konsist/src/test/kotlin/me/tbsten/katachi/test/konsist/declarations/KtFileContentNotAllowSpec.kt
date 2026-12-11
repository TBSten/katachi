package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem
import me.tbsten.katachi.konsist.declarations.KtFileContentModifierProblem

/** `not.allow` and the combinations that cannot be written. */
class KtFileContentNotAllowSpec : FreeSpec({
    "not.allow" - {
        "禁止の行になり、except で一部を通す" {
            dumpOf {
                not.allow(public, `class`, "*Impl").except("LegacyImpl")
                not.allow(`fun`, "*")("*: Context")
                not.allow(`fun`, `interface`, "*")
                not.allow(private, `typealias`, "*")
            } shouldBe """
                prohibited class{public} *Impl except=[LegacyImpl]
                prohibited fun{} * params=(*: Context)
                prohibited interface{fun} *
                prohibited typealias{private} *
            """.trimIndent()
        }

        "クラスの { } の中の not.allow" {
            dumpOf {
                required(`class`, "A") {
                    allow(`val`, "*")
                    not.allow(public, `var`, "*").except("isEnabled")
                }
            } shouldBe """
                required class{} A
                  members:
                    optional val{} *
                    prohibited var{public} * except=[isEnabled]
            """.trimIndent()
        }

        "not.allow(…, anythingElse) は AnythingElseAfterNot" {
            shouldThrow<KatachiKtFileContentLineException> { rulesOf { not.allow(anythingElse) } }.let {
                it.problem shouldBe KtFileContentLineProblem.AnythingElseAfterNot
                it.line shouldBe "not (anything)"
            }
            shouldThrow<KatachiKtFileContentLineException> {
                rulesOf { required(`class`, "A") { not.allow(private, anythingElse) } }
            }.line shouldBe "not private (anything)"
        }
    }

    "付けられない組み合わせ" - {
        "同時に付けられない修飾子は Conflicting" {
            ktFileContentAllowModifierErrorOf { required(public, internal, `class`, "X") }.let {
                it.problem shouldBe KtFileContentModifierProblem.Conflicting
                it.modifiers shouldBe listOf("public", "internal")
                it.line shouldBe "public internal class X"
            }
            ktFileContentAllowModifierErrorOf {
                required(
                    annotated("A1"), annotated("A2"), annotated("A3"), annotated("A4"), annotated("A5"),
                    annotated("A6"), annotated("A7"), annotated("A8"), data, sealed,
                    `class`, "Y",
                )
            }.modifiers shouldBe listOf("sealed", "data")
        }

        "種類に付けられない修飾子は NotApplicable" {
            ktFileContentAllowModifierErrorOf { required(data, `interface`, "X") }.let {
                it.problem shouldBe KtFileContentModifierProblem.NotApplicable
                it.kind shouldBe "interface"
            }
            ktFileContentAllowModifierErrorOf { required(const, `fun`, "x") }.kind shouldBe "fun"
            ktFileContentAllowModifierErrorOf { required(lateinit, `val`, "x") }.kind shouldBe "val"
            ktFileContentAllowModifierErrorOf { required(data, `typealias`, "X") }.kind shouldBe "typealias"
        }

        "fun interface の種類に interface が無いと NotApplicable" {
            ktFileContentAllowModifierErrorOf { required(`fun`, `class`, "X") }.let {
                it.problem shouldBe KtFileContentModifierProblem.NotApplicable
                it.modifiers shouldBe listOf("fun")
                it.kind shouldBe "class"
            }
            dumpOf { allow(`fun`, type, "*") } shouldBe "optional interface{fun} *"
        }

        "クラスの中だけの修飾子をファイル直下に書くと OnlyInClassBody" {
            ktFileContentAllowModifierErrorOf { required(override, `fun`, "x") }.problem shouldBe KtFileContentModifierProblem.OnlyInClassBody
            ktFileContentAllowModifierErrorOf { allow(protected, anythingElse) }.problem shouldBe KtFileContentModifierProblem.OnlyInClassBody
            dumpOf { required(`class`, "A") { required(override, `fun`, "x") } } shouldBe """
                required class{} A
                  members:
                    required fun{override} x
            """.trimIndent()
        }
    }
})

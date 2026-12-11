package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem

/** `primaryConstructor(...)`, `kdoc()` and bodies. */
class KtFileContentConstructorAndKdocSpec : FreeSpec({
    "primaryConstructor(...)" - {
        "private と val でない引数が当たれば通る" {
            judged(ktFileContentDetailKt("class A private constructor(config: String, val id: Int)")) {
                `package`("**")
                allow(`class`, "A") { allow(`val`, "id") }.primaryConstructor(private, "config: String", "val id: Int")
            }.shouldBeEmpty()
        }

        "val と書いていない引数は val のプロパティに当たらない" {
            judged(ktFileContentDetailKt("class A(val id: Int)")) {
                `package`("**")
                allow(`class`, "A") { allow(`val`, "id") }.primaryConstructor("id: Int")
            } shouldBe listOf(
                "A (line 3) | Not allowed: class A | Expected: class A.primaryConstructor(id: Int) | " +
                    "Differs in: primary constructor (is constructor(val id: Int), expected constructor(id: Int))",
            )
        }

        "書いていないコンストラクタは public で引数なし" {
            judged(ktFileContentDetailKt("class A")) {
                `package`("**")
                allow(`class`, "A").primaryConstructor(public)
            }.shouldBeEmpty()
        }

        "可視性が違えば違いに出す" {
            judged(ktFileContentDetailKt("class A(id: Int)")) {
                `package`("**")
                allow(`class`, "A").primaryConstructor(private, anyArgs())
            } shouldBe listOf(
                "A (line 3) | Not allowed: class A | Expected: class A.primaryConstructor(private, anyArgs()) | " +
                    "Differs in: primary constructor (is constructor(id: Int), expected private constructor(...))",
            )
        }

        "object だけの行には書けない" {
            shouldThrow<KatachiKtFileContentLineException> {
                judged(ktFileContentDetailKt("object A")) {
                    `package`("**")
                    allow(`object`, "A").primaryConstructor()
                }
            }.problem shouldBe KtFileContentLineProblem.DetailNotForKind
        }

        "or の修飾子は DetailModifiers" {
            shouldThrow<KatachiKtFileContentLineException> {
                judged(ktFileContentDetailKt("class A")) {
                    `package`("**")
                    allow(`class`, "A").primaryConstructor(private or internal)
                }
            }.problem shouldBe KtFileContentLineProblem.DetailModifiers
        }
    }

    "kdoc() と本体" - {
        "kdoc() は KDoc を求める" {
            judged(ktFileContentDetailKt("/** Doc. */\nfun a() {}\n\nfun b() {}")) {
                `package`("**")
                allow(`fun`, "a")().kdoc()
                allow(`fun`, "b")().kdoc()
            } shouldBe listOf("b (line 6) | Not allowed: fun b() | Expected: fun b().kdoc() | Differs in: KDoc (none, expected one)")
        }

        "expressionBody() / blockBody() / noBody()" {
            judged(ktFileContentDetailKt("fun a() = Unit\nfun b() {}\nabstract class C {\n    abstract fun c()\n}")) {
                `package`("**")
                allow(`fun`, "a")().expressionBody()
                allow(`fun`, "b")().expressionBody()
                allow(abstract, `class`, "C") { allow(abstract, `fun`, "c")().noBody() }
            } shouldBe listOf(
                "b (line 4) | Not allowed: fun b() | Expected: fun b().expressionBody() | " +
                    "Differs in: body (is a block body, expected an expression body)",
            )
        }
    }
})

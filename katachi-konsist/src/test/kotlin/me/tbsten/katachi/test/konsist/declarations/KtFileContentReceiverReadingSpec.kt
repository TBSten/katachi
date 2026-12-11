package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentPatternException
import me.tbsten.katachi.konsist.declarations.KtFileContentPatternKind
import me.tbsten.katachi.konsist.declarations.internal.renderRule

/** Receivers: how their types are read, the mistakes, the fixes and how they are shown. */
class KtFileContentReceiverReadingSpec : FreeSpec({
    "型の読み方" - {
        "型引数は * で受けられる" {
            judged(ktFileContentReceiverKt("fun List<Int>.a() {}")) {
                `package`("**")
                required(`fun`, "List<*>", "a")
            }.shouldBeEmpty()
        }

        "? は nullable で、String は String? に当たらない" {
            judged(ktFileContentReceiverKt("fun String?.a() {}\nfun String.b() {}\nfun String?.c() {}")) {
                `package`("**")
                allow(`fun`, "String?", "a")
                allow(`fun`, "String", "*")
            } shouldBe listOf("String?.c (line 5) | Not allowed: fun String?.c()")
        }

        "パッケージ付きで書かれたレシーバーもパッケージを見ずに当てる" {
            judged(ktFileContentReceiverKt("fun com.example.Hoge.a() {}")) {
                `package`("**")
                required(`fun`, "Hoge", "a")
            }.shouldBeEmpty()
        }

        "関数型のレシーバーは括弧があっても無くても同じに読む" {
            judged(ktFileContentReceiverKt("fun (() -> Unit).a() {}\nfun (() -> Unit).b() {}")) {
                `package`("**")
                required(`fun`, "() -> Unit", "a")
                required(`fun`, "(() -> Unit)", "b")
            }.shouldBeEmpty()
        }
    }

    "書き方の誤り" - {
        "読めないレシーバーのパターンは Receiver" {
            shouldThrow<KatachiKtFileContentPatternException> {
                rulesOf { allow(`fun`, "List<[", "a") }
            }.what shouldBe KtFileContentPatternKind.Receiver
        }

        "パッケージに * を使ったレシーバーは全ての型に当たるので断る" {
            shouldThrow<KatachiKtFileContentPatternException> {
                rulesOf { allow(`fun`, "com.example.*", "a") }
            }.what shouldBe KtFileContentPatternKind.Receiver
        }
    }

    "直し方" - {
        "拡張の宣言を許す行は、レシーバーを付けて出し、貼ればその宣言が通る。型を書いていない拡張プロパティは .type(...) を付けない" {
            val source = ktFileContentReceiverKt("class Sample\nfun List<Int>.a() {}\nval String.b: Int get() = 0\nval String.c get() = 0")
            fixLinesOf(source) {
                `package`("**")
                required(`class`, fileName)
            }.filter { "allow(`" in it }.map { it.substringAfterLast(" / ") } shouldBe listOf(
                "allow(`fun`, \"List<Int>\", \"a\")",
                "allow(`val`, \"String\", \"b\").type(\"Int\")",
                "allow(`val`, \"String\", \"c\")",
            )
            judged(source) {
                `package`("**")
                required(`class`, fileName)
                allow(`fun`, "List<Int>", "a")
                allow(`val`, "String", "b").type("Int")
                allow(`val`, "String", "c")
            }.shouldBeEmpty()
        }
    }

    "表示" - {
        "モデルにレシーバーが入る" {
            dumpOf { required(`fun`, "Hoge", "*")() } shouldBe "required fun{} * receiver=Hoge params=()"
        }

        "行は Kotlin の書き方でレシーバーを名前の前に出す。関数型は括弧に入れる" {
            renderRule(rulesOf { allow(public, `fun`, "Hoge", "to*")().returns("Unit") }.firstDeclaration) shouldBe
                "public fun Hoge.to*(): Unit"
            renderRule(rulesOf { allow(`fun`, "() -> Unit", "a") }.firstDeclaration) shouldBe "fun (() -> Unit).a(...)"
        }
    }
})

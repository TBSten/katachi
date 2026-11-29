package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem

class KtFileContentReceiverSpec : FreeSpec({
    "fun の行" - {
        "required(`fun`, \"Hoge\", \"*\")() は Hoge の拡張関数が 1 つあれば通る" {
            judged(ktFileContentReceiverKt("class Hoge\nfun Hoge.bar() {}")) {
                `package`("**")
                allow(`class`, "Hoge")
                required(`fun`, "Hoge", "*")()
            }.shouldBeEmpty()
        }

        "Hoge の拡張関数が無ければ、レシーバー付きの形で足りないと出す" {
            judged(ktFileContentReceiverKt("fun bar() {}")) {
                `package`("**")
                allow(`fun`, "bar")
                required(`fun`, "Hoge", "*")()
            } shouldBe listOf("* | Missing: fun Hoge.*()")
        }

        "名前が当たってレシーバーが違えば、違いにレシーバーを出す" {
            judged(ktFileContentReceiverKt("fun Other.bar() {}")) {
                `package`("**")
                required(`fun`, "Hoge", "bar")
            } shouldBe listOf(
                "Other.bar (line 3) | Not allowed: fun Other.bar() | Expected: fun Hoge.bar(...) | " +
                    "Differs in: receiver (is Other, expected Hoge)",
            )
        }

        "拡張関数でない関数は、レシーバーを書いた行に当たらない" {
            judged(ktFileContentReceiverKt("fun bar() {}")) {
                `package`("**")
                required(`fun`, "Hoge", "bar")
            } shouldBe listOf(
                "bar (line 3) | Not allowed: fun bar() | Expected: fun Hoge.bar(...) | " +
                    "Differs in: receiver (none, expected Hoge)",
            )
        }

        "レシーバー * は拡張関数ならどれでも当たり、拡張関数でない関数には当たらない" {
            judged(ktFileContentReceiverKt("fun String.a() {}\nfun Int.b() {}\nfun c() {}")) {
                `package`("**")
                allow(`fun`, "*", "*")
            } shouldBe listOf("c (line 5) | Not allowed: fun c()")
        }

        "レシーバーを書かない行は今まで通りレシーバーを見ない" {
            judged(ktFileContentReceiverKt("fun String.a() {}\nfun a() {}")) {
                `package`("**")
                allow(`fun`, "a")
            }.shouldBeEmpty()
        }

        "修飾子とアノテーションの後ろにも書ける" {
            judged(ktFileContentReceiverKt("annotation class Marker\n@Marker\ninternal fun String.a() {}")) {
                `package`("**")
                allow(annotation, `class`, "Marker")
                required(annotated("Marker"), internal, `fun`, "String", "a")
            }.shouldBeEmpty()
        }

        "not.allow(`fun`, \"Context\", \"*\") は Context の拡張関数だけを禁止する" {
            judged(ktFileContentReceiverKt("class Context\nfun Context.a() {}\nfun String.b() {}")) {
                `package`("**")
                allow(`class`, "Context")
                not.allow(`fun`, "Context", "*")
                allow(`fun`, "*")
            } shouldBe listOf(
                "Context.a (line 4) | Not allowed: fun Context.a() | Prohibited by: not fun Context.*(...)",
            )
        }

        "クラスの { } の中のメンバ拡張関数にも書ける" {
            judged(ktFileContentReceiverKt("class Sample {\n    fun String.a() {}\n}")) {
                `package`("**")
                required(`class`, "Sample") { required(`fun`, "String", "a")() }
            }.shouldBeEmpty()
        }
    }

    "val / var の行" - {
        "required(`val`, \"Hoge\", \"*\").type(\"*\") は Hoge の拡張プロパティが 1 つあれば通る" {
            judged(ktFileContentReceiverKt("class Hoge\nval Hoge.size: Int get() = 0")) {
                `package`("**")
                allow(`class`, "Hoge")
                required(`val`, "Hoge", "*").type("*")
            }.shouldBeEmpty()
        }

        "レシーバー・名前・型の 3 つで当てる。型は拡張プロパティでも書いた型を見る" {
            judged(ktFileContentReceiverKt("val String.isBlankish: Boolean get() = true\nval String.length2: Int get() = 0")) {
                `package`("**")
                allow(`val`, "String", "is*").type("Boolean")
            } shouldBe listOf("String.length2 (line 4) | Not allowed: val String.length2: Int")
        }

        "名前が当たってレシーバーが違えば、違いにレシーバーを出す" {
            judged(ktFileContentReceiverKt("val Int.size: Int get() = 0")) {
                `package`("**")
                required(`val`, "String", "size").type("Int")
            } shouldBe listOf(
                "Int.size (line 3) | Not allowed: val Int.size: Int | Expected: val String.size: Int | " +
                    "Differs in: receiver (is Int, expected String)",
            )
        }

        "拡張でないプロパティは、レシーバーを書いた行に当たらない" {
            judged(ktFileContentReceiverKt("val size: Int = 0")) {
                `package`("**")
                required(`val`, "String", "size").type("*")
            } shouldBe listOf(
                "size (line 3) | Not allowed: val size: Int | Expected: val String.size: * | " +
                    "Differs in: receiver (none, expected String)",
            )
        }

        "var と `val` or `var` にも書ける" {
            judged(ktFileContentReceiverKt("var String.a: Int\n    get() = 0\n    set(value) {}\nval String.b: Int get() = 0")) {
                `package`("**")
                required(`var`, "String", "a").type("Int")
                required(`val` or `var`, "String", "b").type("Int")
            }.shouldBeEmpty()
        }

        "型の * は、型を書いていない拡張プロパティには当たらない（拡張でないプロパティと同じ）" {
            judged(ktFileContentReceiverKt("val String.a get() = 0")) {
                `package`("**")
                allow(`val`, "String", "*").type("*")
            } shouldBe listOf("String.a (line 3) | Not allowed: val String.a")
        }

        "レシーバーを書かない行は今まで通りレシーバーを見ない" {
            judged(ktFileContentReceiverKt("val String.a: Int get() = 0\nval a: Int = 0")) {
                `package`("**")
                allow(`val`, "a").type("Int")
            }.shouldBeEmpty()
        }

        "not.allow(`val`, \"Context\", \"*\") は Context の拡張プロパティを禁止する" {
            judged(ktFileContentReceiverKt("class Context\nval Context.a: Int get() = 0\nval b: Int = 0")) {
                `package`("**")
                allow(`class`, "Context")
                not.allow(`val`, "Context", "*")
                allow(`val`, "*")
            } shouldBe listOf(
                "Context.a (line 4) | Not allowed: val Context.a: Int | Prohibited by: not val Context.*",
            )
        }

        "文字列 2 つは関数と同じくレシーバーと名前: allow(`val`, \"String\", \"size\") は String の拡張プロパティ size だけを許す" {
            judged(ktFileContentReceiverKt("val String.size: Int get() = length\nval size: Int = 0")) {
                `package`("**")
                allow(`val`, "String", "size")
            } shouldBe listOf(
                "size (line 4) | Not allowed: val size: Int | Expected: val String.size | Differs in: receiver (none, expected String)",
            )
        }

        "型は .type(...) で書き、2 回書くとエラー" {
            val e = shouldThrow<KatachiKtFileContentLineException> {
                dumpOf { allow(`val`, "a").type("Int").type("Long") }
            }
            e.problem shouldBe KtFileContentLineProblem.DetailWrittenTwice
            e.parameter shouldBe "type"
        }

        "モデルにレシーバーと型が入る" {
            dumpOf { required(public, `val`, "Hoge", "*").type("Int") } shouldBe "required val{public} * receiver=Hoge type=Int"
        }
    }
})

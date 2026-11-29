package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem

class KtFileContentDetailSpec : FreeSpec({
    "context(...)" - {
        "書いた context parameters と一致すれば通る" {
            judged(ktFileContentDetailKt("class Logger\ncontext(logger: Logger) fun log() {}")) {
                `package`("**")
                allow(`class`, "Logger")
                allow(`fun`, "log")().context("logger: Logger")
            }.shouldBeEmpty()
        }

        "context parameters が無ければ違いに出す" {
            judged(ktFileContentDetailKt("fun log() {}")) {
                `package`("**")
                allow(`fun`, "log")().context("*: Logger")
            } shouldBe listOf(
                "log (line 3) | Not allowed: fun log() | Expected: fun log().context(*: Logger) | " +
                    "Differs in: context parameters (are (), expected (*: Logger))",
            )
        }

        "context() は context parameters が無いことを求める" {
            judged(ktFileContentDetailKt("class Logger\ncontext(logger: Logger) fun log() {}")) {
                `package`("**")
                allow(`class`, "Logger")
                allow(`fun`, "log")().context()
            } shouldBe listOf(
                "log (line 4) | Not allowed: fun log() | Expected: fun log().context() | " +
                    "Differs in: context parameters (are (logger: Logger), expected ())",
            )
        }

        "書かない行は context parameters を見ない" {
            judged(ktFileContentDetailKt("class Logger\ncontext(logger: Logger) val name: String get() = \"\"")) {
                `package`("**")
                allow(`class`, "Logger")
                allow(`val`, "name").type("String")
            }.shouldBeEmpty()
        }

        "プロパティの context parameters も読む" {
            judged(ktFileContentDetailKt("class Logger\ncontext(logger: Logger) val name: String get() = \"\"")) {
                `package`("**")
                allow(`class`, "Logger")
                allow(`val`, "name").type("String").context("logger: Logger")
            }.shouldBeEmpty()
        }

        "2 回書くと DetailWrittenTwice" {
            shouldThrow<KatachiKtFileContentLineException> {
                judged(ktFileContentDetailKt("fun log() {}")) {
                    `package`("**")
                    allow(`fun`, "log")().context().context()
                }
            }.problem shouldBe KtFileContentLineProblem.DetailWrittenTwice
        }
    }

    "typeParameters(...)" - {
        "名前・reified・上限が当たれば通る" {
            judged(ktFileContentDetailKt("inline fun <reified T : Any> get(): T = TODO()")) {
                `package`("**")
                allow(inline, `fun`, "get")().typeParameters("reified T : Any")
            }.shouldBeEmpty()
        }

        "書いていない reified は見ない" {
            judged(ktFileContentDetailKt("inline fun <reified T : Any> get(): T = TODO()")) {
                `package`("**")
                allow(inline, `fun`, "get")().typeParameters("T")
            }.shouldBeEmpty()
        }

        "reified が無ければ違いに出す" {
            judged(ktFileContentDetailKt("fun <T> get(): T = TODO()")) {
                `package`("**")
                allow(`fun`, "get")().typeParameters("reified T")
            } shouldBe listOf(
                "get (line 3) | Not allowed: fun get(): T | Expected: fun get().typeParameters(reified T) | " +
                    "Differs in: type parameters (are <T>, expected <reified T>)",
            )
        }

        "where に書いた上限も上限として当たる" {
            judged(ktFileContentDetailKt("interface A\ninterface B\nfun <T> f(t: T) where T : A, T : B {}")) {
                `package`("**")
                allow(`interface`, "*")
                allow(`fun`, "f")(anyArgs()).typeParameters("T : B")
            }.shouldBeEmpty()
        }

        "クラスの out も読む" {
            judged(ktFileContentDetailKt("class Box<out T>")) {
                `package`("**")
                allow(`class`, "Box").typeParameters("out T")
            }.shouldBeEmpty()
        }
    }

    "アクセサ・委譲・backing field" - {
        "getter() は書いた getter を求める" {
            judged(ktFileContentDetailKt("val a: Int get() = 1\nval b: Int = 1")) {
                `package`("**")
                allow(`val`, "a").type("Int").getter()
                allow(`val`, "b").type("Int").getter()
            } shouldBe listOf(
                "b (line 4) | Not allowed: val b: Int | Expected: val b: Int.getter() | Differs in: getter (none written, expected one)",
            )
        }

        "setter(private) は private set を求める" {
            judged(ktFileContentDetailKt("class A {\n    var a: Int = 1\n        private set\n    var b: Int = 1\n}")) {
                `package`("**")
                allow(`class`, "A") {
                    allow(`var`, "a").type("Int").setter(private)
                    allow(`var`, "b").type("Int").setter(private)
                }
            } shouldBe listOf(
                "A.b (line 6) | Not allowed: var b: Int in class A | Expected: var b: Int.setter(private) | " +
                    "Differs in: setter (none written, expected private set)",
            )
        }

        "val の行の setter() は DetailNotForKind" {
            shouldThrow<KatachiKtFileContentLineException> {
                judged(ktFileContentDetailKt("val a = 1")) {
                    `package`("**")
                    allow(`val`, "a").setter()
                }
            }.problem shouldBe KtFileContentLineProblem.DetailNotForKind
        }

        "delegatedBy(\"lazy\") は by lazy を求める" {
            judged(ktFileContentDetailKt("val a by lazy { 1 }\nval b = 1")) {
                `package`("**")
                allow(`val`, "a").delegatedBy("lazy")
                allow(`val`, "b").delegatedBy("lazy")
            } shouldBe listOf(
                "b (line 4) | Not allowed: val b | Expected: val b.delegatedBy(lazy) | Differs in: delegate (none, expected by lazy)",
            )
        }

        "backingField(...) は field の型を見る" {
            judged(ktFileContentDetailKt("class A {\n    val items: List<String>\n        field = mutableListOf()\n    val more: List<String>\n        field: MutableList<String> = mutableListOf()\n}")) {
                `package`("**")
                allow(`class`, "A") {
                    allow(`val`, "items").type("List<String>").backingField("MutableList<*>")
                    allow(`val`, "more").type("List<String>").backingField("MutableList<*>")
                }
            } shouldBe listOf(
                "A.items (line 4) | Not allowed: val items: List<String> in class A | " +
                    "Expected: val items: List<String>.backingField(MutableList<*>) | " +
                    "Differs in: backing field (field, expected field: MutableList<*>)",
            )
        }
    }
})

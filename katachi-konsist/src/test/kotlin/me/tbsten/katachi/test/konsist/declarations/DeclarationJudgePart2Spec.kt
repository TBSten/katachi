@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi

/** Continues [DeclarationJudgeSpec]. */
class DeclarationJudgePart2Spec : FreeSpec({
    "型・引数・戻り値・親の型" - {
        "プロパティの型はパッケージと空白を外して比べ、* が使える" {
            judged(declarationJudgeKt("class Sample {\n    val a: kotlinx.coroutines.flow.StateFlow< Int >\n}")) {
                `package`("**")
                required(`class`, fileName) { required(`val`, "a").type("StateFlow<*>") }
            }.shouldBeEmpty()
        }

        "推論させた型は、型を書いた行に当たらない" {
            judged(declarationJudgeKt("class Sample {\n    val a = 1\n}")) {
                `package`("**")
                required(`class`, fileName) { required(`val`, "a").type("Int") }
            } shouldBe listOf(
                "Sample.a (line 4) | Not allowed: val a in class Sample | Expected: val a: Int | Differs in: type (not written, expected Int)",
            )
        }

        "nullable は区別する" {
            judged(declarationJudgeKt("val name: String? = null")) {
                `package`("**")
                required(`val`, "name").type("String")
            } shouldBe listOf(
                "name (line 3) | Not allowed: val name: String? | Expected: val name: String | Differs in: type (is String?, expected String)",
            )
        }

        "引数は名前と型の並びで比べ、書かなければ問わない" {
            judged(declarationJudgeKt("fun load(a: String, b: Int) {}\nfun save(x: Int) {}\nfun drop(x: Int) {}")) {
                `package`("**")
                required(`fun`, "load")("a: String", "b: Int")
                required(`fun`, "save")()
                required(`fun`, "drop")
            } shouldBe listOf(
                "save (line 4) | Not allowed: fun save(x: Int) | Expected: fun save() | Differs in: parameters (are (x: Int), expected ())",
            )
        }

        "戻り値は、ブロック本体なら Unit、式本体で書いていなければ当たらない" {
            judged(declarationJudgeKt("fun onA() {}\nfun onB(): Unit {}\nfun onC() = Unit")) {
                `package`("**")
                allow(`fun`, "on*")().returns("Unit")
            } shouldBe listOf(
                "onC (line 5) | Not allowed: fun onC()",
            )
        }

        "親の型は、型引数を書かなければ名前で、書けば型引数ごと比べる。いくつも書けばすべて要る" {
            judged(declarationJudgeKt("class Sample : Repository<User>, Closeable")) {
                `package`("**")
                required(`class`, fileName).superclass("Repository", "Closeable")
            }.shouldBeEmpty()
            judged(declarationJudgeKt("class Sample : Repository<User>")) {
                `package`("**")
                required(`class`, fileName).superclass("Repository<Admin>")
            } shouldBe listOf(
                "Sample (line 3) | Not allowed: class Sample : Repository<User> | Expected: class Sample : Repository<Admin> | " +
                    "Differs in: superclass (missing: Repository<Admin>)",
            )
        }
    }

    "deny by default: 行を書かなかった種類は allow list が空" - {
        "import だけを書けば、宣言はすべて違反" {
            judged(declarationJudgeKt("class Anything\nfun whatever() {}")) {
                `package`("**")
                `import`("**")
            } shouldBe listOf(
                "Anything (line 3) | Not allowed: class Anything",
                "whatever (line 4) | Not allowed: fun whatever()",
            )
        }

        "宣言だけを書けば、import はすべて違反" {
            judged(declarationJudgeKt("import android.content.Context\n\nclass Sample")) {
                `package`("**")
                required(`class`, fileName)
            } shouldBe listOf("import android.content.Context (line 3) | Not allowed: ktFileContent { } allows no import here")
        }

        "{ } を付けなくても空の { } と同じで、メンバを置かない" {
            val source = declarationJudgeKt("class Sample {\n    fun a() {}\n}")
            val expected = listOf("Sample.a (line 4) | Not allowed: fun a() in class Sample")
            judged(source) {
                `package`("**")
                required(`class`, fileName)
            } shouldBe expected
            judged(source) {
                `package`("**")
                required(`class`, fileName) { }
            } shouldBe expected
        }
    }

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

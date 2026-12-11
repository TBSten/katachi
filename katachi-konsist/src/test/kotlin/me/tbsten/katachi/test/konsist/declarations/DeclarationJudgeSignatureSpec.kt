@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** Judging a declaration's types, parameters, return type and supertypes, and the kinds no line was written for (deny by default). */
class DeclarationJudgeSignatureSpec : FreeSpec({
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
})

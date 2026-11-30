package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.konsist.declarations.internal.supertypesOf

/**
 * What the matching reads off the text where Konsist's parse is not enough (`KotlinCodeText.kt`,
 * `SupertypeText.kt`, `DeclarationText.kt`): the supertypes around comments, string literals and
 * comparisons and whatever the body holds, the type of an extension property, the annotations before
 * a `context(...)`, and a file that starts with a byte order mark.
 */
class KonsistFactsTextSpec : FreeSpec({
    "親の型の一覧の中のコメントは、親の型に入らない" {
        renderedFactsOf(
            """
            package com.example

            class A :
                Base(), // the base
                Other
            class B : /* the base */ Base(), Other
            class C : Base(), /* nested /* comment */ still */ Other
            """.trimIndent(),
        ) shouldBe listOf(
            "class A : Base, Other",
            "class B : Base, Other",
            "class C : Base, Other",
        )
    }

    "ヘッダの中の比較演算子・文字列・文字・ラムダの括弧で、親の型を読み誤らない" {
        renderedFactsOf(
            """
            package com.example

            class A(val ok: Boolean = 1 < 2) : Base()
            class B(val s: String = "<") : Base()
            class C : Base(x >= 0), Other
            class D : Exception(":)"), Other
            class E(p0: Int = { it > 0 }, p1: List<String>)
            class F(val c: Char = '(') : Base()
            class G(val s: String = ${"\"\"\""}a: (b${"\"\"\""}) : Base()
            """.trimIndent(),
        ) shouldBe listOf(
            "class A : Base",
            "  val ok: Boolean",
            "class B : Base",
            "  val s: String",
            "class C : Base, Other",
            "class D : Exception, Other",
            "class E",
            "class F : Base",
            "  val c: Char",
            "class G : Base",
            "  val s: String",
        )
    }

    "where は行頭やタブの後に書いても、親の型に入らない" {
        renderedFactsOf("package com.example\n\nclass A<T> : Bar\nwhere T : Any\nclass B<T> : Bar\twhere T : Any\n") shouldBe listOf(
            "class A : Bar",
            "class B : Bar",
        )
    }

    "親の型は、ヘッダに書いたものだけで、本体に何が書いてあっても変わらない" {
        for ((header, supertypes) in HEADERS) {
            withClue(header) { supertypesOf(header, "A").map { it.written } shouldBe supertypes }
            for (body in BODIES) {
                val text = "$header\n$body"
                withClue(text) { supertypesOf(text, "A").map { it.written } shouldBe supertypes }
            }
        }
    }

    "本体の中のクラスは、外側の文字列や { を気にせず、自分のヘッダから親の型を読む" {
        renderedFactsOf(
            """
            package com.example

            class Outer(val label: String = "{") : Base() {
                val text = "class Outer : Wrong {"
                // class Inner : Wrong {
                class Inner(val f: () -> Unit = { }) : Other() {
                    val s = "}"
                }
                object Single : Marker
            }

            class Last : FreeSpec({
                "a" { }
            })
            """.trimIndent(),
        ) shouldBe listOf(
            "class Outer : Base",
            "  val label: String",
            "  val text",
            "  class Inner : Other",
            "    val f: () -> Unit",
            "    val s",
            "  object Single : Marker",
            "class Last : FreeSpec",
        )
    }

    "型引数と関数型の引数の末尾のカンマは、正規化した型に残らない" {
        val facts = factsOf("package com.example\n\nval m: Map<String, Int,> = TODO()\nval f: (\n    String,\n    Int,\n) -> Unit = TODO()\n")
        facts.declarations.map { it.propertyType?.canonical } shouldBe listOf("Map<String,Int>", "(String,Int)->Unit")
    }

    "拡張プロパティの型は、受け手ではなく書いた型" {
        renderedFactsOf(
            """
            package com.example

            val String.size2: Int get() = length
            val <T> List<T>.second: T get() = this[1]
            val String.inferred get() = 1
            val Context.dataStoreName: String by lazy { "x" }
            var Foo.Bar.Bar: Map<String, Int>
                get() = TODO()
                set(value) {}
            val String?.orEmpty2: String get() = this ?: ""
            val ((Int) -> Unit).name2: String get() = ""
            """.trimIndent(),
        ) shouldBe listOf(
            "val String.size2: Int",
            "val List<T>.second: T",
            "val String.inferred",
            "val Context.dataStoreName: String",
            "var Foo.Bar.Bar: Map<String, Int>",
            "val String?.orEmpty2: String",
            "val ((Int) -> Unit).name2: String",
        )
    }

    "拡張の受け手は、名前の前に書いたとおりに出す（名前の照合には使わない）" {
        renderedFactsOf(
            "package com.example\n\ninternal fun LicensesScreenUiState.Companion.fake(): LicensesScreenUiState = TODO()\n",
        ) shouldBe listOf("internal fun LicensesScreenUiState.Companion.fake(): LicensesScreenUiState")
        judged("package com.example\n\nfun String.fake() {}\n") {
            `package`("**")
            required(`fun`, "fake")
        } shouldBe emptyList()
    }
})

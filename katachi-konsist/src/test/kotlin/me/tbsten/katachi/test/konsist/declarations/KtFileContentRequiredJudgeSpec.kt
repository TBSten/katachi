@file:Suppress("DEPRECATION")
@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.declarations.KtFileContentScope

/** How required lines are judged, for declarations and imports. */
class KtFileContentRequiredJudgeSpec : FreeSpec({
    "判定" - {
        "* の無い required は、その名前の宣言が無ければ足りない" {
            judged(ktFileContentRequiredKt("class Sample")) {
                `package`("**")
                required(`class`, fileName)
            }.shouldBeEmpty()
            judged(ktFileContentRequiredKt("class Other")) {
                `package`("**")
                required(`class`, fileName); allow(`class`, "*")
            } shouldBe
                listOf("Sample | Missing: class Sample")
        }

        "* のある required は、当たる宣言が 1 つでも複数でもよく、0 件なら足りない" {
            val block: me.tbsten.katachi.konsist.declarations.KtFileContentScope.() -> Unit = {
                `package`("**")
                required(sealed, `interface`, "*Action")
                allow(`class`, "*")
            }
            judged(ktFileContentRequiredKt("sealed interface HomeAction"), block = block).shouldBeEmpty()
            judged(ktFileContentRequiredKt("sealed interface HomeAction\nsealed interface ListAction"), block = block).shouldBeEmpty()
            judged(ktFileContentRequiredKt("class Sample"), block = block) shouldBe listOf("*Action | Missing: sealed interface *Action")
        }

        "{A,B} の required は、どれか 1 つがあれば満たし、どれも無ければ足りない" {
            val block: KtFileContentScope.() -> Unit = {
                `package`("**")
                required(`class`, "{Alpha,Beta}")
            }
            judged(ktFileContentRequiredKt("class Alpha"), block = block).shouldBeEmpty()
            judged(ktFileContentRequiredKt("class Alpha\nclass Beta"), block = block).shouldBeEmpty()
            judged(ktFileContentRequiredKt("class Extra"), block = block) shouldBe listOf(
                "Extra (line 3) | Not allowed: class Extra",
                "{Alpha,Beta} | Missing: class {Alpha,Beta}",
            )
        }

        "* のある required に名前だけ当たる宣言は、形違いにまとめず余計と足りないの 2 件" {
            judged(ktFileContentRequiredKt("interface HomeAction")) {
                `package`("**")
                required(sealed, `interface`, "*Action")
            } shouldBe listOf(
                "HomeAction (line 3) | Not allowed: interface HomeAction",
                "*Action | Missing: sealed interface *Action",
            )
        }

        "名前がパターンの required の行には、その名前への改名を勧めない" {
            fixesOf(ktFileContentRequiredKt("interface HomeAction")) {
                `package`("**")
                required(sealed, `interface`, "*Action")
            }.first() shouldNotContain
                "Rename it to *Action"
            val braces = fixesOf(ktFileContentRequiredKt("class Extra")) {
                `package`("**")
                required(`class`, "{Alpha,Beta}")
            }.first()
            braces shouldNotContain "Rename it to {Alpha,Beta}"
            braces shouldContain "Move it to a file of another role"
            // A name that is not a pattern is still offered.
            fixesOf(ktFileContentRequiredKt("class Extra")) {
                `package`("**")
                required(`class`, fileName)
            }.first() shouldContain "Rename it to Sample"
        }

        "名前がパターンの required の行が足りないとき、別の形で許された宣言を Found に出さない" {
            val block: KtFileContentScope.() -> Unit = {
                `package`("**")
                required(sealed, type, "*Action")
                allow(data, `class`, "*")
            }
            judged(ktFileContentRequiredKt("data class HomeAction"), block = block) shouldBe
                listOf("*Action | Missing: sealed (class or interface) *Action")
            fixesOf(ktFileContentRequiredKt("data class HomeAction"), block).single().none { it.startsWith("Change the declaration") } shouldBe true
        }

        "* の無い allow は、その宣言が無くても違反にならない" {
            judged(ktFileContentRequiredKt("class Sample")) {
                `package`("**")
                required(`class`, fileName)
                allow(`class`, "Default$fileName")
                allow(`object`, "Companion")
            }.shouldBeEmpty()
        }

        "required と allow が同じ種類に並ぶと、どちらも allow list の 1 行で、ほかの宣言は余計" {
            val block: me.tbsten.katachi.konsist.declarations.KtFileContentScope.() -> Unit = {
                `package`("**")
                required(`class`, fileName)
                allow(`class`, "*Helper")
            }
            judged(ktFileContentRequiredKt("class Sample\nclass FormatHelper"), block = block).shouldBeEmpty()
            judged(ktFileContentRequiredKt("class Sample\nclass Extra"), block = block) shouldBe listOf("Extra (line 4) | Not allowed: class Extra")
        }

        "required だけを書いた宣言の一覧も、allow list は required の行だけ" {
            judged(ktFileContentRequiredKt("class Sample\nclass Extra\nfun free() {}")) {
                `package`("**")
                required(`class`, fileName)
            } shouldBe
                listOf("Extra (line 4) | Not allowed: class Extra", "free (line 5) | Not allowed: fun free()")
        }

        "クラスの本体の中の required も、無ければ足りない" {
            judged(ktFileContentRequiredKt("class Sample {\n    fun load() {}\n}")) {
                `package`("**")
                required(`class`, fileName) {
                    required(`val`, "uiState")
                    required(`fun`, "on*")
                    allow(`fun`, "load")
                }
            } shouldBe listOf("Sample.uiState | Missing: val uiState in class Sample", "Sample.on* | Missing: fun on*(...) in class Sample")
        }

        "名前だけ当たる宣言は required でも 1 件の形違いにまとめる" {
            judged(ktFileContentRequiredKt("class Sample")) {
                `package`("**")
                required(data, `class`, fileName)
            } shouldBe listOf(
                "Sample (line 3) | Not allowed: class Sample | Expected: data class Sample | Differs in: modifiers (missing: data)",
            )
        }
    }

    "import の行" - {
        "* の有無にかかわらず許すだけで、禁止の行は禁止" {
            dumpOf {
                `import`("com.example.App")
                `import`("androidx.compose.**")
                not.`import`("android.content.Context")
            } shouldBe """
                import com.example.App optional
                import androidx.compose.** optional
                import android.content.Context prohibited
            """.trimIndent()
        }

        "* の無い import の行に当たる import が無くても違反にならない" {
            judged(ktFileContentRequiredKt("class Sample")) {
                `package`("**")
                `import`("com.example.App")
                required(`class`, fileName)
            }.shouldBeEmpty()
        }
    }
})

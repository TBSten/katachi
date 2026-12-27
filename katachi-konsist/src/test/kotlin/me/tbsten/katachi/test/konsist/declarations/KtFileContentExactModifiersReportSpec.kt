@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.internal.renderRule
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** Exact modifiers: what stays as it was, and what the report says. */
class KtFileContentExactModifiersReportSpec : FreeSpec({
    "今のままのもの" - {
        "アノテーションは書いたものが要り、書かなかったものは問わない" {
            judged(ktFileContentExactModifiersKt("@Inject @Suppress(\"unused\") class FooImpl")) {
                `package`("**")
                allow(annotated("Inject"), `class`, "*Impl")
            }.shouldBeEmpty()
        }

        "allow(private, anythingElse) は private が付いていればほかの修飾子は問わない" {
            judged(ktFileContentExactModifiersKt("private suspend fun helper() {}\nprivate inline fun other() {}")) {
                `package`("**")
                allow(private, anythingElse)
            }.shouldBeEmpty()
        }

        "not.allow(…) は書いた修飾子が付いていれば、ほかの修飾子があっても禁止する" {
            judged(ktFileContentExactModifiersKt("internal class XManager\nclass Other")) {
                `package`("**")
                allow(internal.optional(), `class`, "*")
                not.allow(`class`, "*Manager")
            } shouldBe listOf("XManager (line 3) | Not allowed: internal class XManager | Prohibited by: not class *Manager")
        }
    }

    "出力" - {
        "余計な修飾子の直し方は、行に .optional() を足すか、宣言から外すか" {
            ktFileContentExactModifiersFixesOf(ktFileContentExactModifiersKt("suspend inline fun execute() {}")) {
                `package`("**")
                allow(`fun`, "execute")
            }.single().let { fixes ->
                fixes[0] shouldBe "Add suspend.optional(), inline.optional() to the line at ${fixes[0].substringAfter(" at ")}"
                fixes[0].substringAfter(" at ").startsWith("KtFileContentExactModifiersReportSpec.kt:") shouldBe true
                fixes[1] shouldBe "Remove suspend, inline from the declaration"
            }
        }

        "宣言を直す案内は .optional() の修飾子を落とした Kotlin の宣言の形で出す" {
            ktFileContentExactModifiersFixesOf(ktFileContentExactModifiersKt("inline fun Sample() {}")) {
                `package`("**")
                required(suspend.optional(), `fun`, fileName)
            }.single()
                .first { it.startsWith("Change the declaration to: ") } shouldBe "Change the declaration to: fun Sample(...)"
            judged(ktFileContentExactModifiersKt("inline fun Sample() {}")) {
                `package`("**")
                required(suspend.optional(), `fun`, fileName)
            }.single()
                .substringAfter("Expected: ").substringBefore(" |") shouldBe "suspend.optional() fun Sample(...)"
        }

        "余計な修飾子も数えて、行の候補のうち近いほうと比べる" {
            // Without counting `abstract` as one more, data (written first) and open would tie.
            judged(ktFileContentExactModifiersKt("abstract class Sample")) {
                `package`("**")
                required(data or open, `class`, fileName)
            }.single()
                .substringAfter("Differs in: ") shouldBe "modifiers (missing: open)"
        }

        "足りないだけの宣言には .optional() の直し方を出さない" {
            ktFileContentExactModifiersFixesOf(ktFileContentExactModifiersKt("fun load() {}")) {
                `package`("**")
                allow(suspend, `fun`, "load")
            }.single().none { it.startsWith("Add ") } shouldBe true
        }

        "public を求める行に private の宣言は足りないとだけ言い、private を余計な修飾子にしない" {
            judged(ktFileContentExactModifiersKt("private fun load() {}")) {
                `package`("**")
                required(public, `fun`, "load")
            }.single().let {
                it.substringAfter("Differs in: ") shouldBe "modifiers (missing: public)"
            }
            ktFileContentExactModifiersFixesOf(ktFileContentExactModifiersKt("private fun load() {}")) {
                `package`("**")
                required(public, `fun`, "load")
            }.single().none { it.startsWith("Add ") } shouldBe true
        }

        "Found のある足りない宣言にも、余計な修飾子の直し方を出す" {
            ktFileContentExactModifiersFixesOf(ktFileContentExactModifiersKt("open class Sample")) {
                `package`("**")
                required(`class`, fileName)
                allow(anythingElse)
            }.single().take(2).map { it.substringBefore(" at ") } shouldBe listOf(
                "Add open.optional() to the line",
                "Remove open from the declaration",
            )
        }

        "余計な宣言を許す直し方は、宣言の修飾子をすべて書いた行" {
            ktFileContentExactModifiersFixesOf(ktFileContentExactModifiersKt("internal data class Extra(val a: Int)")) {
                `package`("**")
                required(`fun`, "x")
            }.first().last().let {
                it.substringAfterLast(": ") shouldBe "allow(internal, data, `class`, \"Extra\") { allow(`val`, \"*\") }"
            }
            ktFileContentExactModifiersFixesOf(ktFileContentExactModifiersKt("fun interface Listener { fun on() }")) {
                `package`("**")
                required(`fun`, "x")
            }.first().last().let {
                it.substringAfterLast(": ") shouldBe "allow(`fun`, `interface`, \"Listener\") { allow(`fun`, \"*\") }"
            }
            ktFileContentExactModifiersFixesOf(ktFileContentExactModifiersKt("class Plain")) {
                `package`("**")
                required(`fun`, "x")
            }.first().last().let {
                it.substringAfterLast(": ") shouldBe "allow(`class`, \"Plain\")"
            }
        }

        "規則の描画では .optional() の修飾子を書いたとおりに出す" {
            rulesOf {
                allow(suspend.optional(), `fun`, "execute")
                allow((internal or private).optional(), data, `class`, "*")
                allow(internal or private, suspend.optional(), `fun`, "run")
            }.declarations?.lines.orEmpty().map(::renderRule) shouldBe listOf(
                "suspend.optional() fun execute(...)",
                "(internal or private).optional() data class *",
                "(internal or private) suspend.optional() fun run(...)",
            )
        }

        "役割ページの表でも .optional() の修飾子を書いたとおりに出す" {
            val page = rolePageOf {
                "UseCase".role {
                    example("GetUserUseCase")
                    layout { "src" / "*UseCase".ktFile() }
                    ktFileContent {
                        `package`("**")
                        required(`class`, fileName) { required(suspend.optional(), operator, `fun`, "invoke") }
                    }
                }
            }.getValue("UseCase.md")
            page.lines() shouldContain "| `suspend.optional() operator fun invoke(...)` | required |"
        }
    }
})

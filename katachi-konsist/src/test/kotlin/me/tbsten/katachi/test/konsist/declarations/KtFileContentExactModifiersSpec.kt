
@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.declarations.KtFileContentScope

class KtFileContentExactModifiersSpec : FreeSpec({
    "書かなかった修飾子" - {
        "書かなかった修飾子が付いた宣言には当たらない" {
            judged(ktFileContentExactModifiersKt("suspend fun execute() {}")) {
                `package`("**")
                allow(`fun`, "execute")
            } shouldBe listOf(
                "execute (line 3) | Not allowed: suspend fun execute() | Expected: fun execute(...) | " +
                    "Differs in: modifiers (has suspend, which the line does not allow)",
            )
        }

        "書いた修飾子だけの宣言に当たり、足りなければ今までどおり足りないと言う" {
            judged(ktFileContentExactModifiersKt("suspend fun load() {}")) {
                `package`("**")
                allow(suspend, `fun`, "load")
            }.shouldBeEmpty()
            judged(ktFileContentExactModifiersKt("fun load() {}")) {
                `package`("**")
                allow(suspend, `fun`, "load")
            } shouldBe listOf(
                "load (line 3) | Not allowed: fun load() | Expected: suspend fun load(...) | Differs in: modifiers (missing: suspend)",
            )
        }

        "余計な修飾子がいくつもあれば Kotlin の順に並べる" {
            judged(ktFileContentExactModifiersKt("suspend inline fun execute() {}")) {
                `package`("**")
                allow(`fun`, "execute")
            }.single().let {
                it.substringAfter("Differs in: ") shouldBe "modifiers (has suspend, inline, which the line does not allow)"
            }
        }

        "required の行も同じ読み方で、余計な修飾子のある宣言は形違い" {
            judged(ktFileContentExactModifiersKt("open class Sample")) {
                `package`("**")
                required(`class`, fileName)
            } shouldBe listOf(
                "Sample (line 3) | Not allowed: open class Sample | Expected: class Sample | " +
                    "Differs in: modifiers (has open, which the line does not allow)",
            )
        }

        "fun interface の fun も修飾子なので、fun を書かない interface の行には当たらない" {
            judged(ktFileContentExactModifiersKt("fun interface Sample { fun run() }")) {
                `package`("**")
                allow(`interface`, fileName)
            }.single().let {
                it.substringAfter("Differs in: ") shouldBe "modifiers (has fun, which the line does not allow)"
            }
            judged(ktFileContentExactModifiersKt("fun interface Sample { fun run() }")) {
                `package`("**")
                allow(`fun`, `interface`, fileName) { allow(`fun`, "run")() }
            }.shouldBeEmpty()
            judged(ktFileContentExactModifiersKt("interface Sample")) {
                `package`("**")
                allow(`fun`, `interface`, fileName)
            }.single().let {
                it.substringAfter("Differs in: ") shouldBe "modifiers (missing: fun)"
            }
        }

        "fun interface の余計な fun には .optional() ではなく `fun`, `interface` と書く直し方を出す" {
            for (line in listOf<KtFileContentScope.() -> Unit>({ allow(`interface`, fileName) }, { allow(`class` or `interface`, fileName) })) {
                // No package declaration, so that the interface is the only failure.
                ktFileContentExactModifiersFixesOf("fun interface Sample { fun run() }\n", line).single().map { it.substringBefore(" at ") }.take(2) shouldBe listOf(
                    "Write `fun`, `interface` in the line",
                    "Remove fun from the declaration",
                )
            }
            ktFileContentExactModifiersFixesOf(ktFileContentExactModifiersKt("internal fun interface Sample { fun run() }")) {
                `package`("**")
                allow(`interface`, fileName)
            }.single()
                .map { it.substringBefore(" at ") }.take(3) shouldBe listOf(
                    "Add internal.optional() to the line",
                    "Write `fun`, `interface` in the line",
                    "Remove internal, fun from the declaration",
                )
        }
    }

    "Kotlin の既定の修飾子" - {
        "修飾子を書かない行は class X にも public class X にも final class X にも当たる" {
            judged(ktFileContentExactModifiersKt("class A\npublic class B\nfinal class C")) {
                `package`("**")
                allow(`class`, "*")
            }.shouldBeEmpty()
        }

        "修飾子を書かない行は open class X にも internal class X にも当たらない" {
            judged(ktFileContentExactModifiersKt("open class A\ninternal class B")) {
                `package`("**")
                allow(`class`, "*")
            } shouldBe listOf(
                "A (line 3) | Not allowed: open class A",
                "B (line 4) | Not allowed: internal class B",
            )
        }

        "allow(public, …) と allow(…) は同じ宣言に当たる" {
            val source = ktFileContentExactModifiersKt("class A\npublic class B\ninternal class C\nopen class D")
            judged(source) {
                `package`("**")
                allow(public, `class`, "*")
            } shouldBe judged(source) {
                `package`("**")
                allow(`class`, "*")
            }
        }
    }

    ".optional() の修飾子" - {
        "suspend.optional() は suspend が付いていても付いていなくても当たる" {
            judged(ktFileContentExactModifiersKt("fun execute() {}")) {
                `package`("**")
                allow(suspend.optional(), `fun`, "execute")
            }.shouldBeEmpty()
            judged(ktFileContentExactModifiersKt("suspend fun execute() {}")) {
                `package`("**")
                allow(suspend.optional(), `fun`, "execute")
            }.shouldBeEmpty()
            judged(ktFileContentExactModifiersKt("inline fun execute() {}")) {
                `package`("**")
                allow(suspend.optional(), `fun`, "execute")
            }.single().let {
                it.substringAfter("Differs in: ") shouldBe "modifiers (has inline, which the line does not allow)"
            }
        }

        "(internal or private).optional() は可視性なし・internal・private のどれにも当たり、protected には当たらない" {
            judged(ktFileContentExactModifiersKt("class Sample {\n    fun a() {}\n    internal fun b() {}\n    private fun c() {}\n    protected fun d() {}\n}")) {
                `package`("**")
                required(`class`, fileName) { allow((internal or private).optional(), `fun`, "*") }
            } shouldBe listOf("Sample.d (line 7) | Not allowed: protected fun d() in class Sample")
        }

        "必須の修飾子と並べると、必須のほうは要る" {
            val line: KtFileContentScope.() -> Unit = {
                `package`("**")
                allow((internal or private).optional(), data, `class`, "*") { allow(`val`, "*") }
            }
            judged(ktFileContentExactModifiersKt("data class A(val a: Int)\ninternal data class B(val b: Int)"), block = line).shouldBeEmpty()
            judged(ktFileContentExactModifiersKt("internal class C"), block = line).single().let {
                it shouldBe "C (line 3) | Not allowed: internal class C"
            }
        }

        "or の束ねは少なくとも 1 つで、束ねたものがいくつ付いていても当たる" {
            val line: KtFileContentScope.() -> Unit = {
                `package`("**")
                allow(suspend or inline, `fun`, "*")
            }
            judged(ktFileContentExactModifiersKt("suspend fun a() {}\ninline fun b() {}\nsuspend inline fun c() {}"), block = line).shouldBeEmpty()
            judged(ktFileContentExactModifiersKt("fun d() {}\nsuspend operator fun e() {}"), block = line) shouldBe listOf(
                "d (line 3) | Not allowed: fun d()",
                "e (line 4) | Not allowed: suspend operator fun e()",
            )
        }
    }
})

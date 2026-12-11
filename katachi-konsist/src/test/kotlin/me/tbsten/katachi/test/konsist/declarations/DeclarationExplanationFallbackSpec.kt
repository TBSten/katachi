@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.internal.DeclarationVerdict

/** What the explanation says for a file it cannot explain, and which verdicts count as allowed. */
class DeclarationExplanationFallbackSpec : FreeSpec({
    "説明できないファイル" - {
        "ブロックがあるファイルで投げると、そのファイルだけ unexplainedReason で、ほかは答える" {
            val run = explainedRun(
                "src/main/kotlin/com/example/Broken.kt" to declarationExplanationKt("class Broken"),
                "src/main/kotlin/com/example/Fine.kt" to declarationExplanationKt("class Fine"),
            ) {
                if (fileName == "Broken") throw IllegalStateException("no rules for Broken\nsecond line")
                required(`class`, fileName)
            }
            // The check stops at the first file that throws: a constraint answers as a whole.
            run.failures.isFailure shouldBe true
            val explanations = run.explanations.getOrThrow()
            explanations[0].unexplainedReason shouldBe "IllegalStateException: no rules for Broken"
            explanations[0].declarations.shouldBeEmpty()
            explanations[1].verdicts() shouldContainExactly listOf("Fine Allowed [class Fine]")
        }

        "どのファイルにも行を書かないブロックは、検査も説明も例外にならず、宣言をすべて許されないと判定する" {
            val run = explainedRun("src/main/kotlin/com/example/Sample.kt" to declarationExplanationKt("class Sample")) { }
            run.failures.isSuccess shouldBe true
            val explanations = run.explanations.getOrThrow()
            explanations.single().declarationsChecked shouldBe true
            explanations.single().unexplainedReason shouldBe null
            explanations.single().declarations.map { "${it.name} ${it.verdict.name}" } shouldBe listOf("Sample Unexpected")
        }
    }

    "DeclarationVerdict.isAllowed は Allowed と AllowedByAnythingElse だけ" {
        DeclarationVerdict.entries.filter { it.isAllowed } shouldContainExactly
            listOf(DeclarationVerdict.Allowed, DeclarationVerdict.AllowedByAnythingElse)
    }
})

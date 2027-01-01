
@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.internal.DeclarationVerdict
import me.tbsten.katachi.test.pbt.PBT_SEED
import me.tbsten.katachi.test.pbt.checkTrials
import me.tbsten.katachi.test.pbt.pbtTrials

/**
 * How `ktFileContent { }` explains each top-level declaration to the IDE plugin, and that the
 * explanation never disagrees with the check (plan V8): a declaration is not allowed exactly when
 * the check rejects it, and a line is missing exactly when the check says `Missing:`.
 */
class DeclarationExplanationSpec : FreeSpec({
    "宣言ごとの verdict と決めた行" - {
        "許可の行に当たれば Allowed で、当たった行を書いた順にすべて" {
            judgedAndExplained(declarationExplanationKt("class Sample\nclass Other")) {
                allow(`class`, "*")
                required(`class`, fileName)
            }.explanation.verdicts() shouldContainExactly listOf(
                "Sample Allowed [class *, class Sample]",
                "Other Allowed [class *]",
            )
        }

        "anythingElse だけに当たれば AllowedByAnythingElse で、その行" {
            judgedAndExplained(declarationExplanationKt("class Sample\nprivate fun helper() {}")) {
                required(`class`, fileName)
                allow(private, anythingElse)
            }.explanation.verdicts()[1] shouldStartWith "helper AllowedByAnythingElse [private"
        }

        "禁止の行は Prohibited、名前だけ当たれば Mismatched と違い、どれにも当たらなければ Unexpected" {
            val explanation = judgedAndExplained(declarationExplanationKt("class FooImpl\nclass Sample\nfun stray() {}")) {
                not.allow(`class`, "*Impl")
                required(`interface`, fileName)
            }.explanation
            explanation.verdicts() shouldContainExactly listOf(
                "FooImpl Prohibited [not class *Impl]",
                "Sample Mismatched [interface Sample]",
                "stray Unexpected []",
            )
            explanation.declarations[1].difference shouldBe "kind (is class, expected interface)"
            explanation.declarations.map { it.kind } shouldContainExactly listOf("class", "class", "fun")
            explanation.declarations.map { it.line } shouldContainExactly listOf(3, 4, 5)
        }

        "オーバーロードは宣言ごとに決まる" {
            judgedAndExplained(declarationExplanationKt("fun load(a: String) {}\nfun load(a: Int) {}")) {
                required(`fun`, "load")("a: String")
            }.explanation.verdicts() shouldContainExactly listOf(
                "load Allowed [fun load(a: String)]",
                "load Mismatched [fun load(a: String)]",
            )
        }

        "fileName で書いた行は、そのファイルの値で描く" {
            judgedAndExplained(declarationExplanationKt("class HealthService"), path = "src/main/kotlin/com/example/HealthService.kt") {
                required(`class`, fileName)
            }.explanation.declarations.single().rules.single().text shouldBe "class HealthService"
        }

        "行の宣言元は書いた行。ヘルパー関数に書いた行はヘルパーの行" {
            val explanation = judgedAndExplained(declarationExplanationKt("class Sample\nval logger = 1")) {
                required(`class`, fileName)
                allowLoggerHelper()
            }.explanation
            explanation.declarations[0].rules.single().declaredAt.fileName shouldBe "DeclarationExplanationSpec.kt"
            explanation.declarations[1].rules.single().declaredAt shouldBe helperLineSite.shouldNotBeNull()
            helperLineSite?.fileName shouldBe "DeclarationExplanationSpecSupport.kt"
        }

        "必須の行に当たる宣言が無ければ missing に入る" {
            judgedAndExplained(declarationExplanationKt("interface Sample")) {
                required(`interface`, fileName)
                required(`class`, "Default$fileName").superclass(fileName)
            }.explanation.missing.map { it.text } shouldContainExactly listOf("class DefaultSample : Sample")
        }

        "下限に足りない anythingElse の行も missing に入る" {
            val result = judgedAndExplained(declarationExplanationKt("class Sample\nprivate fun helper() {}")) {
                required(`class`, fileName)
                allow(private, anythingElse).count(min = 2)
            }
            result.explanation.missing.map { it.text } shouldContainExactly listOf("private (anything).count(min = 2)")
            inconsistenciesOf(result.failures, result.explanation).shouldBeEmpty()
        }

        "import だけのブロックも宣言を判定し、どの宣言も Unexpected と説明する" {
            val explanation = judgedAndExplained(declarationExplanationKt("class Anything")) { `import`("**") }.explanation
            explanation.declarationsChecked shouldBe true
            explanation.verdicts() shouldBe listOf("Anything Unexpected []")
        }
    }

    "許可された宣言のメンバ" - {
        "{ } の無い行で許可した class は Allowed のまま、メンバは Unexpected と説明する（検査はメンバを違反にする）" {
            val result = judgedAndExplained(declarationExplanationKt("data class Sample(val id: Int) {\n    fun show() {}\n}")) { allow(data, `class`, "Sample") }
            val sample = result.explanation.declarations.single()
            sample.verdict shouldBe DeclarationVerdict.Allowed
            sample.members.map { "${it.kind} ${it.name} ${it.verdict} line ${it.line}" } shouldContainExactly listOf(
                "val id Unexpected line 3",
                "fun show Unexpected line 4",
            )
            listOf("id", "show").forEach { member ->
                withClue("the check rejects $member") { result.failures.any { it.declaration?.contains(member) == true } shouldBe true }
            }
        }

        "{ } のある行は、メンバをその中の行で決める" {
            val sample = judgedAndExplained(declarationExplanationKt("data class Sample(val id: Int) {\n    fun show() {}\n}")) {
                allow(data, `class`, "Sample") { allow(`val`, "id") }
            }.explanation.declarations.single()
            sample.members.map { "${it.name} ${it.verdict}" } shouldContainExactly listOf("id Allowed", "show Unexpected")
        }

        "メンバを持たない宣言と許可されなかった宣言の members は空" {
            val explanation = judgedAndExplained(declarationExplanationKt("class Sample\nfun stray() {}")) { allow(`class`, "Sample") }.explanation
            explanation.declarations.map { it.members } shouldContainExactly listOf(emptyList(), emptyList())
        }
    }

    "検査との一致" - {
        "ケース表のすべてで、許可でない宣言 ⇔ 違反、missing ⇔ Missing:" {
            for (case in CASES) {
                val result = judgedAndExplained(case.source, block = case.block)
                withClue("${case.name}\n${case.source}\nfailures: ${result.failures}\nexplained: ${result.explanation.verdicts()}") {
                    inconsistenciesOf(result.failures, result.explanation).shouldBeEmpty()
                }
            }
        }

        "生成したケースでも成り立つ" {
            checkTrials(
                property = "explanation agrees with the check",
                trials = pbtTrials(60),
                seed = PBT_SEED + 50,
                generate = { random -> random.genCase() },
                shrinks = { it.shrinks() },
                describe = ::describeCase,
            ) { case ->
                val result = judgedAndExplained(sourceOf(case), case.path) { writeCase(case) }
                inconsistenciesOf(result.failures, result.explanation).shouldBeEmpty()
            }
        }

        "実際の検査の 1 回の中で、同じ subject に対して一致する" {
            val run = explainedRun(
                "src/main/kotlin/com/example/HealthService.kt" to declarationExplanationKt("class HealthService\nfun stray() {}"),
                "src/main/kotlin/com/example/UserService.kt" to declarationExplanationKt("object UserService"),
                "src/main/kotlin/com/example/notes.txt" to "not Kotlin",
            ) {
                required(`class`, fileName)
                allow(`object`, "*Factory")
            }
            val explanations = run.explanations.getOrThrow()
            explanations.map { it.file } shouldContainExactly listOf(
                "src/main/kotlin/com/example/HealthService.kt",
                "src/main/kotlin/com/example/UserService.kt",
            )
            val failures = run.failures.getOrThrow()
            for (explanation in explanations) {
                inconsistenciesOf(failures.filter { it.file == explanation.file }, explanation).shouldBeEmpty()
            }
            explanations[1].verdicts() shouldContainExactly listOf("UserService Mismatched [class UserService]")
        }
    }
})

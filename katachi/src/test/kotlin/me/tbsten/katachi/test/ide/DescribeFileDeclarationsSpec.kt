package me.tbsten.katachi.test.ide

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.ide.internal.DefinitionProblemKind

/** fileDeclarations in the described definition. */
class DescribeFileDeclarationsSpec : FreeSpec({
    "fileDeclarations" - {
        "explainDeclarations = false なら説明は null で、投げる制約も呼ばれない" {
            val definition = explainedDefinition().definitionOf(explainedProject(), explainDeclarations = false)
            definition.roles.flatMap { it.constraints }.map { it.fileDeclarations } shouldBe listOf(null, null, null)
            definition.problems.shouldBeEmpty()
        }

        "package の行と import は、判定と許した行つきで書き、説明しない側は null のまま" {
            val files = explainedDefinition().definitionOf(explainedProject()).roles.first { it.name == "Service" }
                .constraints.first { it.name == "explains itself" }.fileDeclarations.shouldNotBeNull()

            val healthy = files.first { it.file == "src/service/HealthService.kt" }
            healthy.packageLine.shouldNotBeNull().let { line ->
                line.name shouldBe "com.example"
                line.line shouldBe 1
                line.verdict shouldBe "Allowed"
                line.rules.map { it.text } shouldBe listOf("package(\"com.**\")")
            }
            healthy.imports.shouldNotBeNull().map { "${it.path} ${it.line} ${it.verdict}" } shouldBe listOf("java.util.List 2 Unexpected")
            // A file the constraint says nothing of the package for has none: an older katachi writes none either.
            files.first { it.file == "src/service/UserServiceBad.kt" }.let {
                it.packageLine.shouldBeNull()
                it.imports.shouldBeNull()
            }
        }

        "DeclarationExplaining を実装しない制約は null" {
            val service = explainedDefinition().definitionOf(explainedProject()).roles.first { it.name == "Service" }
            service.constraints.first { it.name == "does not" }.fileDeclarations.shouldBeNull()
            service.constraints.first { it.name == "explains itself" }.fileDeclarations.shouldNotBeNull().map { it.file } shouldBe listOf(
                "src/service/Broken.kt",
                "src/service/HealthService.kt",
                "src/service/UserServiceBad.kt",
            )
        }

        "投げた制約は null と ExplanationFailed（detail に役割）で、ほかは答える" {
            val definition = explainedDefinition().definitionOf(explainedProject())
            definition.roles.first { it.name == "Thrower" }.constraints.single().fileDeclarations.shouldBeNull()
            val problem = definition.problems.single()
            problem.kind shouldBe DefinitionProblemKind.ExplanationFailed
            problem.detail shouldBe "Thrower"
            problem.message shouldContain "IllegalStateException: cannot explain Thrower"
            (problem.message.contains("second line")) shouldBe false
        }

        "maxExplainedFiles で打ち切ると先頭だけを説明し、ExplanationTruncated を 1 つ足す" {
            val definition = explainedDefinition().definitionOf(explainedProject(), maxExplainedFiles = 2)
            val explained = definition.roles.first { it.name == "Service" }.constraints.first { it.name == "explains itself" }
            explained.fileDeclarations.shouldNotBeNull().map { it.file } shouldBe listOf("src/service/Broken.kt", "src/service/HealthService.kt")
            definition.roles.first { it.name == "Thrower" }.constraints.single().fileDeclarations.shouldBeNull()
            definition.problems.map { it.kind } shouldContainExactly listOf(DefinitionProblemKind.ExplanationTruncated)
        }

        "line を持たない宣言は書かず、line は常に int" {
            val definition = unplacedDefinition().definitionOf(unplacedProject())
            val declarations = definition.roles.single().constraints.single().fileDeclarations.shouldNotBeNull().single().declarations
            declarations.map { it.name } shouldContainExactly listOf("Placed")
            declarations.single().line shouldBe 3
        }

        "落ちたのが .kt 以外だけなら、予算が .kt を全部入れていれば ExplanationTruncated も ExplanationFailed も出ない" {
            val definition = budgetDefinition().definitionOf(budgetProject(), maxExplainedFiles = 2)
            definition.roles.single().constraints.single().fileDeclarations.shouldNotBeNull().map { it.file } shouldContainExactly
                listOf("docs/c.kt", "docs/d.kt")
            definition.problems.shouldBeEmpty()
        }

        "予算が .kt の途中で尽きても .md は渡し続け、.kt だけを落として ExplanationTruncated を 1 つ" {
            val definition = budgetDefinition().definitionOf(budgetProject(), maxExplainedFiles = 1)
            definition.roles.single().constraints.single().fileDeclarations.shouldNotBeNull().map { it.file } shouldContainExactly
                listOf("docs/c.kt")
            definition.problems.map { it.kind } shouldContainExactly listOf(DefinitionProblemKind.ExplanationTruncated)
        }

        "予算が 0 なら .kt を 1 つも説明せず null で、ExplanationTruncated だけ" {
            val definition = budgetDefinition().definitionOf(budgetProject(), maxExplainedFiles = 0)
            definition.roles.single().constraints.single().fileDeclarations.shouldBeNull()
            definition.problems.map { it.kind } shouldContainExactly listOf(DefinitionProblemKind.ExplanationTruncated)
        }

        "walk が失敗したら説明しない" {
            val definition = explainedDefinition().definitionOf(rootlessProject())
            definition.roles.flatMap { it.constraints }.map { it.fileDeclarations }.distinct() shouldBe listOf(null)
            definition.problems.map { it.kind } shouldContainExactly listOf(DefinitionProblemKind.WalkFailed)
        }
    }
})

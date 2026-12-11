@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.dsl.Summary
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.konsist.katachi.KatachiInvalidDefinitionArgumentException
import me.tbsten.katachi.konsist.katachi.katachiDefinition

/** Borrowing `katachiDefinition`'s four Roles one by one into the user's own groups. */
class KatachiDefinitionBorrowSpec : FreeSpec({
    "katachiDefinition.<役割>(...) で、四つの役割を自分の group にばらして借りられる" {
        val (architecture, violations) = borrowRun(*RECOMMENDED_FILES) {
            "Meta".group {
                katachiDefinition.entry(rootPackage = "com.example")
                katachiDefinition.group(rootPackage = "com.example")
                katachiDefinition.role(rootPackage = "com.example")
                katachiDefinition.architectureTest(rootPackage = "com.example")
            }
        }

        violations shouldBe emptyList()
        architecture.allRoles.map { it.qualifiedName }.filter { it.startsWith("Meta.") } shouldBe listOf(
            "Meta.ArchitectureDefinitionEntry",
            "Meta.GroupDefinition",
            "Meta.RoleDefinition",
            "Meta.ArchitectureTest",
        )
    }

    "借りた役割も推奨の制約で検査し、借りなかった役割のファイルはどの役割にも当てはまらない" {
        val (_, violations) = borrowRun(
            *RECOMMENDED_FILES,
            "$SOURCE/api/ControllerRole.kt" to CONTROLLER_ROLE + "\nclass Helper\n",
        ) {
            katachiDefinition.role(rootPackage = "com.example")
        }

        violations.unsatisfiedPaths() shouldBe listOf("$SOURCE/api/ControllerRole.kt")
        violations.filterIsInstance<UnexpectedFile>().map { it.path }.sorted() shouldBe listOf(
            "$SOURCE/ProjectArchitecture.kt",
            "$SOURCE/ProjectArchitectureTest.kt",
            "$SOURCE/api/ApiGroup.kt",
        )
    }

    "借りるときのオプションは引数で変えられ、後ろのラムダは役割の中に書かれる" {
        val files = RECOMMENDED_FILES.map { (path, text) ->
            if (path.endsWith("ApiGroup.kt")) "$SOURCE/api/ApiSection.kt" to text.replace("apiGroup", "apiSection") else path to text
        }.toTypedArray()
        val (architecture, violations) = borrowRun(*files) {
            katachiDefinition.entry(rootPackage = "com.example")
            katachiDefinition.group(
                rootPackage = "com.example",
                name = "SectionDefinition",
                fileName = "*Section",
                content = { not.`import`("com.other.**") },
            ) {
                summary = "One section per directory"
            }
            katachiDefinition.role(rootPackage = "com.example")
            katachiDefinition.architectureTest(rootPackage = "com.example")
        }

        violations shouldBe emptyList()
        architecture.allRoles.single { it.name == "SectionDefinition" }[Summary] shouldBe "One section per directory"
    }

    "借りるときの引数も、間違いを全部 1 つの例外で呼び出しの位置つきで報告する" {
        val failure = shouldThrow<KatachiInvalidDefinitionArgumentException> {
            architecture {
                katachiDefinition.group(rootPackage = "com/example", moduleDir = "../outside", fileName = "Group.kt")
            }
        }

        failure.problems.map { it.argument } shouldBe listOf("rootPackage", "moduleDir", "fileName")
        failure.declaredAt.fileName shouldBe "KatachiDefinitionBorrowSpec.kt"
    }
})

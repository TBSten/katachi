@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.konsist.katachi.katachiDefinition
import me.tbsten.katachi.konsist.konsist

/**
 * `katachiDefinition()` end to end: a project laid out the recommended way reports nothing, and
 * each shape it is there to keep reports the file that broke it.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.konsist.test` にしてはいけない（FixtureProject.kt と同じ理由）。
 */
class KatachiDefinitionSpec : FreeSpec({
    "推奨の配置なら、違反は 1 件も出ない" {
        definitionRun(*RECOMMENDED_FILES) shouldBe emptyList()
    }

    "どの役割の制約も評価される（評価されない制約は UncheckedFileConstraint で報告される）" {
        // Without this, an empty answer above could also be the answer of a run that evaluated nothing.
        val violations = definitionRun(*RECOMMENDED_FILES, withFileConstraintCheck = false)
        violations.map { it.label }.distinct() shouldBe listOf("UncheckedFileConstraint")
        violations.size shouldBe 4
    }

    "入口に group の関数を書くと、入口のファイルが違反になる" {
        val violations = definitionRun(
            *RECOMMENDED_FILES,
            "$SOURCE/ProjectArchitecture.kt" to ENTRY.replace(
                "val projectArchitecture",
                "fun me.tbsten.katachi.dsl.DeclarationContainerScope.misplacedGroup() = Unit\n\nval projectArchitecture",
            ),
        )
        violations.unsatisfiedPaths() shouldBe listOf("$SOURCE/ProjectArchitecture.kt")
    }

    "group のファイルの関数名がファイル名と違うと違反になる" {
        val violations = definitionRun(
            *RECOMMENDED_FILES,
            "$SOURCE/api/ApiGroup.kt" to API_GROUP.replace("apiGroup", "api"),
        )
        violations.unsatisfiedPaths() shouldBe listOf("$SOURCE/api/ApiGroup.kt")
    }

    "名前がぶつかるときは、ファイル名の後ろ（group は Group の前）に語を足した関数名でもよい" {
        definitionRun(
            *RECOMMENDED_FILES,
            "$SOURCE/api/ApiGroup.kt" to API_GROUP.replace("apiGroup", "apiLayerGroup"),
            "$SOURCE/api/ControllerRole.kt" to CONTROLLER_ROLE.replace("controller()", "controllerModule()"),
        ) shouldBe emptyList()

        val violations = definitionRun(
            *RECOMMENDED_FILES,
            "$SOURCE/api/ControllerRole.kt" to CONTROLLER_ROLE.replace("controller()", "endpoint()"),
        )
        violations.unsatisfiedPaths() shouldBe listOf("$SOURCE/api/ControllerRole.kt")
    }

    "group のファイルが宣言の package とディレクトリが違うと違反になる" {
        val violations = definitionRun(
            *RECOMMENDED_FILES,
            "$SOURCE/api/ApiGroup.kt" to API_GROUP.replace("package com.example.api", "package com.example.data"),
        )
        violations.unsatisfiedPaths() shouldBe listOf("$SOURCE/api/ApiGroup.kt")
    }

    "role のファイルに private でない宣言を足すと違反になる" {
        val violations = definitionRun(
            *RECOMMENDED_FILES,
            "$SOURCE/api/ControllerRole.kt" to CONTROLLER_ROLE + "\nclass Helper\n",
        )
        violations.unsatisfiedPaths() shouldBe listOf("$SOURCE/api/ControllerRole.kt")
    }

    "どの役割にも当てはまらないファイルは UnexpectedFile になる" {
        val violations = definitionRun(*RECOMMENDED_FILES, "$SOURCE/api/Notes.kt" to "package com.example.api\n")
        violations.filterIsInstance<UnexpectedFile>().map { it.path } shouldBe listOf("$SOURCE/api/Notes.kt")
    }

    "group の import は自由で、content { } で禁止を足すと違反になる" {
        val importsOther = "$SOURCE/api/ApiGroup.kt" to API_GROUP.replace("import ", "import com.other.Thing\nimport ")

        definitionRun(*RECOMMENDED_FILES, importsOther) shouldBe emptyList()
        definitionRun(*RECOMMENDED_FILES, importsOther, group = { content { not.`import`("com.other.**") } })
            .unsatisfiedPaths() shouldBe listOf("$SOURCE/api/ApiGroup.kt")
    }

    "recommendedContent = false にすると、その役割の推奨の制約が外れる" {
        val wrongName = "$SOURCE/api/ApiGroup.kt" to API_GROUP.replace("apiGroup", "api")

        definitionRun(*RECOMMENDED_FILES, wrongName, group = { recommendedContent = false }) shouldBe emptyList()
    }

    "enabled = false にすると、その役割のファイルはどの役割にも当てはまらない" {
        val violations = definitionRun(*RECOMMENDED_FILES, architectureTest = { enabled = false })

        violations.filterIsInstance<UnexpectedFile>().map { it.path } shouldBe listOf("$SOURCE/ProjectArchitectureTest.kt")
    }

    "役割名とファイル名を変えると、新しい名前のファイルが対象になる" {
        val files = RECOMMENDED_FILES.map { (path, text) ->
            if (path.endsWith("ApiGroup.kt")) "$SOURCE/api/ApiSection.kt" to text.replace("apiGroup", "apiSection") else path to text
        }.toTypedArray()

        definitionRun(*files, group = { name = "SectionDefinition"; fileName = "*Section" }) shouldBe emptyList()
    }

    "katachiDefinition() が宣言する役割の宣言位置は、どれも katachiDefinition() を呼んだ行を指す" {
        // The four roles are written inside katachi-konsist, so the first frame outside katachi --
        // the call -- is the one place they all point at.
        val line = Throwable().stackTrace.first().lineNumber + 1
        val roles = architecture { katachiDefinition(rootPackage = "com.example") }.allRoles

        roles.size shouldBe 4
        roles.map { it.declaredAt }.distinct() shouldBe listOf(DeclarationSite("KatachiDefinitionSpec.kt", line))
    }
})

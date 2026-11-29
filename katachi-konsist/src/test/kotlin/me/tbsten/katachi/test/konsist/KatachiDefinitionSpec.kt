@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)

package me.tbsten.katachi.test.konsist

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.diff.DiffWeight
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.ArchitectureScope
import me.tbsten.katachi.dsl.GroupScope
import me.tbsten.katachi.dsl.Summary
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konsist.katachi.KatachiDefinitionConfig
import me.tbsten.katachi.konsist.katachi.KatachiDefinitionRoleConfig
import me.tbsten.katachi.konsist.katachi.KatachiInvalidDefinitionArgumentException
import me.tbsten.katachi.konsist.katachi.katachiDefinition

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
        violations.unsatisfied() shouldBe listOf("$SOURCE/ProjectArchitecture.kt")
    }

    "group のファイルの関数名がファイル名と違うと違反になる" {
        val violations = definitionRun(
            *RECOMMENDED_FILES,
            "$SOURCE/api/ApiGroup.kt" to API_GROUP.replace("apiGroup", "api"),
        )
        violations.unsatisfied() shouldBe listOf("$SOURCE/api/ApiGroup.kt")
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
        violations.unsatisfied() shouldBe listOf("$SOURCE/api/ControllerRole.kt")
    }

    "group のファイルが宣言の package とディレクトリが違うと違反になる" {
        val violations = definitionRun(
            *RECOMMENDED_FILES,
            "$SOURCE/api/ApiGroup.kt" to API_GROUP.replace("package com.example.api", "package com.example.data"),
        )
        violations.unsatisfied() shouldBe listOf("$SOURCE/api/ApiGroup.kt")
    }

    "role のファイルに private でない宣言を足すと違反になる" {
        val violations = definitionRun(
            *RECOMMENDED_FILES,
            "$SOURCE/api/ControllerRole.kt" to CONTROLLER_ROLE + "\nclass Helper\n",
        )
        violations.unsatisfied() shouldBe listOf("$SOURCE/api/ControllerRole.kt")
    }

    "どの役割にも当てはまらないファイルは UnexpectedFile になる" {
        val violations = definitionRun(*RECOMMENDED_FILES, "$SOURCE/api/Notes.kt" to "package com.example.api\n")
        violations.filterIsInstance<UnexpectedFile>().map { it.path } shouldBe listOf("$SOURCE/api/Notes.kt")
    }

    "group の import は自由で、content { } で禁止を足すと違反になる" {
        val importsOther = "$SOURCE/api/ApiGroup.kt" to API_GROUP.replace("import ", "import com.other.Thing\nimport ")

        definitionRun(*RECOMMENDED_FILES, importsOther) shouldBe emptyList()
        definitionRun(*RECOMMENDED_FILES, importsOther, group = { content { not.`import`("com.other.**") } })
            .unsatisfied() shouldBe listOf("$SOURCE/api/ApiGroup.kt")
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

    "group の名前は name で変えられ、四つの役割の qualifiedName もそれに続く" {
        lateinit var readBack: String
        val architecture = architecture {
            katachiDefinition(rootPackage = "com.example", name = "ArchitectureDefinition") { readBack = contextOf<KatachiDefinitionConfig>().name }
        }

        architecture.groups.map { it.name } shouldBe listOf("ArchitectureDefinition")
        architecture.allRoles.map { it.qualifiedName } shouldBe listOf(
            "ArchitectureDefinition.ArchitectureDefinitionEntry",
            "ArchitectureDefinition.GroupDefinition",
            "ArchitectureDefinition.RoleDefinition",
            "ArchitectureDefinition.ArchitectureTest",
        )
        readBack shouldBe "ArchitectureDefinition"
        definitionRun(*RECOMMENDED_FILES, name = "ArchitectureDefinition") shouldBe emptyList()
    }

    "diffWeight は既定で定義の 3 役割が 10・テストは書かず、役割ごとに変えられる" {
        fun Architecture.weights() = allRoles.associate { it.name to it[DiffWeight] }

        architecture { katachiDefinition(rootPackage = "com.example") }.weights() shouldBe mapOf(
            "ArchitectureDefinitionEntry" to 10.0,
            "GroupDefinition" to 10.0,
            "RoleDefinition" to 10.0,
            "ArchitectureTest" to null,
        )
        architecture {
            katachiDefinition(
                rootPackage = "com.example",
                group = { diffWeight = 3.0 },
                role = { diffWeight = null },
                architectureTest = { diffWeight = 0.5 },
            )
        }.weights() shouldBe mapOf(
            "ArchitectureDefinitionEntry" to 10.0,
            "GroupDefinition" to 3.0,
            "RoleDefinition" to null,
            "ArchitectureTest" to 0.5,
        )
        architecture {
            katachiDefinition.role(rootPackage = "com.example", diffWeight = 2.0)
            katachiDefinition.group(rootPackage = "com.example")
        }.weights() shouldBe mapOf("RoleDefinition" to 2.0, "GroupDefinition" to 10.0)
    }

    "additional の中では設定を読めて、残りのファイルの役割を足せる" {
        val violations = definitionRun(
            *RECOMMENDED_FILES,
            "$SOURCE/Support.kt" to "package com.example\n",
            additional = { config ->
                "DefinitionSupport".role {
                    layout { "architecture-test/src/test/kotlin/${config.rootPackage.replace('.', '/')}/Support.kt".file() }
                }
            },
        )

        violations shouldBe emptyList()
    }

    "additional で四つの役割と同じ名前を宣言すると、重複として報告される" {
        shouldThrow<me.tbsten.katachi.dsl.KatachiDuplicateDeclarationException> {
            definitionRun(*RECOMMENDED_FILES, additional = { "GroupDefinition".role { } })
        }
    }

    "rootPackage と moduleDir がその形でなければ、呼び出しの位置つきで止まる" {
        val invalidPackage = shouldThrow<KatachiInvalidDefinitionArgumentException> {
            definitionRun(*RECOMMENDED_FILES, rootPackage = "com/example")
        }
        invalidPackage.problems.map { it.argument } shouldBe listOf("rootPackage")
        invalidPackage.problems.single().value shouldBe "com/example"
        invalidPackage.declaredAt.fileName shouldBe "KatachiDefinitionSpec.kt"

        shouldThrow<KatachiInvalidDefinitionArgumentException> {
            definitionRun(*RECOMMENDED_FILES, moduleDir = "../outside")
        }.problems.map { it.argument } shouldBe listOf("moduleDir")

        shouldThrow<KatachiInvalidDefinitionArgumentException> {
            definitionRun(*RECOMMENDED_FILES, group = { fileName = "Group.kt" })
        }.problems.map { it.argument } shouldBe listOf("group.fileName")
    }

    "引数が複数間違っていたら、最初で止めずに全部を 1 つの例外で報告する" {
        val failure = shouldThrow<KatachiInvalidDefinitionArgumentException> {
            definitionRun(
                *RECOMMENDED_FILES,
                rootPackage = "com/example",
                moduleDir = "../outside",
                entry = { fileName = "ProjectArchitecture.kt" },
                role = { fileName = "Role.kt" },
            )
        }

        failure.problems.map { it.argument } shouldBe listOf("rootPackage", "moduleDir", "entry.fileName", "role.fileName")
        failure.problems.map { it.value } shouldBe listOf("com/example", "../outside", "ProjectArchitecture.kt", "Role.kt")
        failure.message.orEmpty().lines().count { it.startsWith("  - ") } shouldBe 4
    }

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

        violations.unsatisfied() shouldBe listOf("$SOURCE/api/ControllerRole.kt")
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
        failure.declaredAt.fileName shouldBe "KatachiDefinitionSpec.kt"
    }
})

private const val SOURCE = "architecture-test/src/test/kotlin/com/example"

private const val ENTRY = """
package com.example

import com.example.api.apiGroup
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture

@OptIn(ExperimentalKatachiApi::class)
val projectArchitecture: Architecture = architecture { apiGroup() }
"""

private const val API_GROUP = """
package com.example.api

import me.tbsten.katachi.dsl.DeclarationContainerScope

fun DeclarationContainerScope.apiGroup() = "Api".group { controller() }
"""

private const val CONTROLLER_ROLE = """
package com.example.api

import me.tbsten.katachi.dsl.DeclarationContainerScope

fun DeclarationContainerScope.controller() = "Controller".role { }

private fun helper() = Unit
"""

private val RECOMMENDED_FILES: Array<Pair<String, String>> = arrayOf(
    "$SOURCE/ProjectArchitecture.kt" to ENTRY,
    "$SOURCE/ProjectArchitectureTest.kt" to "package com.example\n\nclass ProjectArchitectureTest\n",
    "$SOURCE/api/ApiGroup.kt" to API_GROUP,
    "$SOURCE/api/ControllerRole.kt" to CONTROLLER_ROLE,
)

private fun List<Violation>.unsatisfied(): List<String> = filterIsInstance<UnsatisfiedFileConstraint>().map { it.path }.distinct()

/**
 * One run of the check over a throwaway project holding [sources] (a later pair of the same path
 * replaces an earlier one), with `katachiDefinition()` as the whole definition.
 *
 * The call is written here, not in a shared wrapper: its declaration site is the first frame outside
 * katachi, and [KatachiInvalidDefinitionArgumentException] reports it.
 */
private fun definitionRun(
    vararg sources: Pair<String, String>,
    rootPackage: String = "com.example",
    moduleDir: String = "architecture-test",
    name: String = "KatachiDefinition",
    entry: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    group: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    role: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    architectureTest: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    additional: GroupScope.(KatachiDefinitionConfig) -> Unit = {},
    withFileConstraintCheck: Boolean = true,
): List<Violation> = fixtureProject(*sources.toMap().toList().toTypedArray()) { root ->
    val projectArchitecture = architecture {
        files = wholeTree()
        "Fixture".role { layout { "gradlew".file() } }
        katachiDefinition(
            rootPackage = rootPackage,
            moduleDir = moduleDir,
            name = name,
            entry = entry,
            group = group,
            role = role,
            architectureTest = architectureTest,
            additional = { additional(contextOf<KatachiDefinitionConfig>()) },
        )
    }
    if (withFileConstraintCheck) {
        projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
    } else {
        projectArchitecture.validate(RealFileSystem(root))
    }
}

/**
 * One run of the check over a throwaway project holding [sources], with [definition] written in
 * the architecture beside a role for the fixture's own `gradlew`. Returns the architecture too,
 * so a test can read the roles it declared.
 */
private fun borrowRun(
    vararg sources: Pair<String, String>,
    definition: ArchitectureScope.() -> Unit,
): Pair<Architecture, List<Violation>> = fixtureProject(*sources.toMap().toList().toTypedArray()) { root ->
    val projectArchitecture = architecture {
        files = wholeTree()
        "Fixture".role { layout { "gradlew".file() } }
        definition()
    }
    projectArchitecture to projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
}

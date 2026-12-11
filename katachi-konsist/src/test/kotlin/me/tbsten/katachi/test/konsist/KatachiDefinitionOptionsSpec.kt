@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.diff.DiffWeight
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.konsist.katachi.KatachiDefinitionConfig
import me.tbsten.katachi.konsist.katachi.KatachiInvalidDefinitionArgumentException
import me.tbsten.katachi.konsist.katachi.katachiDefinition

/** `katachiDefinition()`'s options: the group's name, diffWeight, additional Roles, and arguments of the wrong shape. */
class KatachiDefinitionOptionsSpec : FreeSpec({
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
        invalidPackage.declaredAt.fileName shouldBe "KatachiDefinitionSpecSupport.kt"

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
})

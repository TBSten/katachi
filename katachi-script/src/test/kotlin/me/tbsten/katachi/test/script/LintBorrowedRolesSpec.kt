package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

/** `lint` on borrowing katachiDefinition's Roles one by one (KATACHI-491). */
class LintBorrowedRolesSpec : FreeSpec({
    "katachiDefinition の 4 つの役割を個別に借りていたら、全部の場所を出して 1 で止まる（KATACHI-491）" {
        val project = gradleProject(
            "ProjectArchitecture.kt" to """
                val architecture = architecture {
                    katachiDefinition.entry(rootPackage = "com.example")
                    katachiDefinition.group(rootPackage = "com.example")
                }
            """.trimIndent(),
            "Meta/MetaGroup.kt" to """
                fun DeclarationContainerScope.metaGroup() = "Meta".group {
                    katachiDefinition.role(rootPackage = "com.example") { summary = "role" }
                    katachiDefinition.architectureTest(rootPackage = "com.example")
                }
            """.trimIndent(),
        )
        val run = runCapturing(project, listOf("lint"), gradle = FakeGradle(json = definitionJson()))

        run.status shouldBe 1
        run.out shouldContain "katachiDefinition.entry / group / role / architectureTest を 4 つとも個別に借りています（エラー）:"
        run.out shouldContain "ProjectArchitecture.kt:2 katachiDefinition.entry(...)"
        run.out shouldContain "ProjectArchitecture.kt:3 katachiDefinition.group(...)"
        run.out shouldContain "MetaGroup.kt:2 katachiDefinition.role(...)"
        run.out shouldContain "MetaGroup.kt:3 katachiDefinition.architectureTest(...)"
        run.out shouldContain "katachiDefinition(...) 1 回にまとめられます"
        run.err shouldContain "katachiDefinition(...) にまとめるまで終了コード 1"
        val en = runCapturing(project, listOf("lint"), gradle = FakeGradle(json = definitionJson()), env = mapOf("KATACHI_LANG" to "en"))
        en.status shouldBe 1
        en.err shouldContain "all four roles of katachiDefinition are borrowed one by one"
    }

    "他の指摘があるときも、借り方の指摘は最後に出して 1 で止まる（KATACHI-491）" {
        val project = gradleProject(
            "InlineRole.kt" to "val inline = \"Inline\".role {\n    ktFileContent { }\n}",
            "Borrow.kt" to """
                val borrowed = architecture {
                    katachiDefinition.entry()
                    katachiDefinition.group()
                    katachiDefinition.role()
                    katachiDefinition.architectureTest()
                }
            """.trimIndent(),
        )
        val gradle = FakeGradle(json = definitionJson(roles = listOf(roleJson("Inline", "InlineRole.kt", constraints = 1))))
        val run = runCapturing(project, listOf("lint"), gradle = gradle)

        run.status shouldBe 1
        run.out shouldContain "Role の中に制約"
        run.out.indexOf("を 4 つとも個別に借りています") shouldBeGreaterThan run.out.indexOf("Role の中に制約")
    }

    "3 つだけ・katachiDefinition(...) でまとめ済み・コメントと文字列の中は、借り方の指摘にしない（KATACHI-491）" {
        val three = gradleProject(
            "Three.kt" to "val a = architecture {\n    katachiDefinition.entry()\n    katachiDefinition.group()\n    katachiDefinition.role()\n}",
        )
        runCapturing(three, listOf("lint"), gradle = FakeGradle(json = definitionJson())).status shouldBe 0

        val merged = gradleProject(
            "Merged.kt" to "val a = architecture { katachiDefinition(rootPackage = \"com.example\") }",
        )
        runCapturing(merged, listOf("lint"), gradle = FakeGradle(json = definitionJson())).status shouldBe 0

        val notCode = gradleProject(
            "NotCode.kt" to """
                // katachiDefinition.entry(), katachiDefinition.group(), katachiDefinition.role(), katachiDefinition.architectureTest()
                val text = "katachiDefinition.entry() katachiDefinition.group() katachiDefinition.role() katachiDefinition.architectureTest()"
                val other = architecture {
                    something.entry()
                    other.group()
                    other.role()
                    other.architectureTest()
                }
            """.trimIndent(),
        )
        val run = runCapturing(notCode, listOf("lint"), gradle = FakeGradle(json = definitionJson()))
        run.status shouldBe 0
        run.out shouldNotContain "個別に借りています"
    }

    "katachiDefinition(...) が足した Role と group は、分けていないファイルにも他の指摘にも数えない（KATACHI-545）" {
        val project = gradleProject(
            "ProjectArchitecture.kt" to """
                val projectArchitecture: Architecture = architecture {
                    katachiDefinition(
                        rootPackage = "com.example.test.architecture",
                    )
                    "App".role { layout { "app".anyFile() } }
                }
            """.trimIndent(),
        )
        val definitionRoles = listOf("ArchitectureDefinitionEntry", "GroupDefinition", "RoleDefinition", "ArchitectureTest")
            .map { roleJson(it, "ProjectArchitecture.kt", line = 3, groupPath = listOf("KatachiDefinition")) }
        val gradle = FakeGradle(
            json = definitionJson(
                groups = listOf(groupJson("KatachiDefinition", "ProjectArchitecture.kt", line = 2)),
                roles = definitionRoles + roleJson("App", "ProjectArchitecture.kt", line = 5),
            ),
        )
        val run = runCapturing(project, listOf("lint"), gradle = gradle)

        run.status shouldBe 0
        run.out shouldNotContain "分けていないファイル"
        run.out shouldNotContain "ArchitectureDefinitionEntry"
    }
})

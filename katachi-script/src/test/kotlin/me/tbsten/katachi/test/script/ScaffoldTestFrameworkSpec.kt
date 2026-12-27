package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText

/** The test framework and kotest style `scaffold` writes the check in (KATACHI-301). */
class ScaffoldTestFrameworkSpec : FreeSpec({
    "scaffold" - {
        "--test-framework kotest は FunSpec で書く" {
            val project = gradleProjectWithToolchain(toolchain = 21)

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0", "--test-framework", "kotest"), env = javaHome())

            run.status shouldBe 0
            run.out shouldContain "テスト:       kotest の FunSpec（--test-framework）"
            project.architectureTest().readText() shouldContain "class ProjectArchitectureTest : FunSpec({\n    test(\"the project matches its declaration\") {\n"
        }

        "--test-framework kotest-free のように kotest の書き方を選べる (KATACHI-301)" {
            val project = gradleProjectWithToolchain(toolchain = 21)

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0", "--test-framework", "kotest-free"), env = javaHome())

            run.status shouldBe 0
            run.out shouldContain "テスト:       kotest の FreeSpec（--test-framework）"
            project.architectureTest().readText() shouldBe
                """
                |@file:OptIn(ExperimentalKatachiApi::class)
                |
                |package com.example.test.architecture
                |
                |import io.kotest.core.spec.style.FreeSpec
                |import me.tbsten.katachi.ExperimentalKatachiApi
                |import me.tbsten.katachi.check.FileConstraintCheck
                |import me.tbsten.katachi.check.assert
                |
                |class ProjectArchitectureTest : FreeSpec({
                |    "the project matches its declaration" {
                |        projectArchitecture.assert(FileConstraintCheck())
                |    }
                |})
                |
                """.trimMargin()
            project.resolve("architecture-test/build.gradle.kts").readText() shouldContain "io.kotest:kotest-runner-junit5"
        }

        "入れ子の書き方は ProjectArchitecture の中にテストを置き、kotest-annotation は @Test の関数にする" {
            val cases = mapOf(
                "kotest-describe" to "class ProjectArchitectureTest : DescribeSpec({\n    describe(\"ProjectArchitecture\") {\n        it(\"the project matches its declaration\") {\n            projectArchitecture.assert()\n        }\n    }\n})\n",
                "kotest-word" to "class ProjectArchitectureTest : WordSpec({\n    \"ProjectArchitecture\" should {\n        \"the project matches its declaration\" {\n",
                "kotest-annotation" to "class ProjectArchitectureTest : AnnotationSpec() {\n    @Test\n    fun `the project matches its declaration`() {\n        projectArchitecture.assert()\n    }\n}\n",
            )
            for ((framework, expected) in cases) {
                val project = gradleProjectWithToolchain(toolchain = 21)
                val args = listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0", "--no-konsist", "--test-framework", framework)

                runCapturing(project, args, env = javaHome() + ("KATACHI_LANG" to "en")).status shouldBe 0

                project.architectureTest().readText() shouldContain expected
            }
        }

        "preferences.testFramework の kotest-<style> も読み、知らない書き方は止まる" {
            val project = projectWithWorkdir("""{"meta": {}, "preferences": {"testFramework": "kotest-behavior"}, "steps": []}""")
            project.resolve("build.gradle.kts").writeText("plugins {\n    kotlin(\"jvm\") version \"2.4.10\" apply false\n}\n")

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome())

            run.status shouldBe 0
            run.out shouldContain "kotest の BehaviorSpec（preferences.testFramework）"
            project.architectureTest().readText() shouldContain "Given(\"ProjectArchitecture\") {"

            val unknown = runCapturing(project, listOf("scaffold", "--package", "com.example", "--test-framework", "kotest-freee"), env = javaHome())
            unknown.status shouldBe 2
            unknown.err shouldContain "--test-framework は junit5 / kotest / kotest-fun /"
        }

        "チェックリストの preferences に知らない値があれば、何も作らずに使い方の誤り（2）で止まる" {
            val cases = mapOf(
                """{"testFramework": "spock"}""" to "preferences.testFramework",
                """{"dependencyStyle": "toml"}""" to "preferences.dependencyStyle",
            )
            for ((preferences, key) in cases) {
                val project = projectWithWorkdir("""{"meta": {}, "preferences": $preferences, "steps": []}""")
                project.resolve("build.gradle.kts").writeText("plugins {\n    kotlin(\"jvm\") version \"2.4.10\" apply false\n}\n")

                val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome())

                run.status shouldBe 2
                run.err shouldContain key
                project.resolve("architecture-test").exists() shouldBe false
            }
        }
    }
})

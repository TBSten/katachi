package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.io.path.createDirectories
import kotlin.io.path.createParentDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import me.tbsten.katachi.script.internal.fileUriOf

/** `scaffold`'s options: --dry-run, --force over an earlier run, --katachi against the catalog, --module-dir, and --option=value (KATACHI-418, KATACHI-420). */
class ScaffoldOptionsSpec : FreeSpec({
    "scaffold" - {
        "scaffold --dry-run は何も書かずに作る内容を出す" {
            val project = createTempDirectory("katachi-project-")
            project.resolve("settings.gradle.kts").writeText("rootProject.name = \"p\"\ninclude(\":app\")\n")
            project.resolve("build.gradle.kts").writeText("plugins {\n    kotlin(\"jvm\") version \"2.4.10\" apply false\n}\n")
            project.resolve("app").createDirectories()
            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0", "--dry-run"), env = mapOf("JAVA_HOME" to System.getProperty("java.home")))
            run.status shouldBe 0
            run.out shouldContain "include 追加: yes"
            run.out shouldContain "--dry-run のため何も書きませんでした。"
            project.resolve("architecture-test").exists() shouldBe false
        }

        "scaffold は --package が無ければ例つきで止まる" {
            val run = runCapturing(createTempDirectory("katachi-project-"), listOf("scaffold"))
            run.status shouldBe 2
            run.err shouldContain "--package が必要です（例: --package com.example.app）"
        }

        "--force で作り直すとき、残したファイルを「作成しました」に並べない（KATACHI-418）" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            val args = listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0")
            runCapturing(project, args, env = javaHome()).status shouldBe 0
            val architecture = project.resolve("architecture-test/src/test/kotlin/com/example/test/architecture/ProjectArchitecture.kt")
            architecture.writeText("// written by hand\n")

            val again = runCapturing(project, args + "--force", env = javaHome())

            again.status shouldBe 0
            again.out shouldContain "すでにあるので残しました: ${fileUriOf(architecture)}"
            val created = again.out.substringAfter("== 作成しました").lines()
            created shouldNotContain fileUriOf(architecture)
            created shouldContain fileUriOf(architecture.resolveSibling("ProjectArchitectureTest.kt"))
        }

        "別のパッケージで --force すると、前のパッケージの生成テストが残っていることを知らせる（KATACHI-418）" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            val first = runCapturing(project, listOf("scaffold", "--package", "com.first", "--katachi", "0.4.0"), env = javaHome())
            first.status shouldBe 0
            first.err shouldNotContain "別のパッケージで作った検査用テスト"
            val oldTest = project.resolve("architecture-test/src/test/kotlin/com/first/test/architecture/ProjectArchitectureTest.kt")

            val second = runCapturing(project, listOf("scaffold", "--package", "com.second", "--katachi", "0.4.0", "--force"), env = javaHome())

            second.status shouldBe 0
            second.err shouldContain "別のパッケージで作った検査用テストが残っています:\n    ${fileUriOf(oldTest)}\n"
            second.err shouldNotContain fileUriOf(project.resolve("architecture-test/src/test/kotlin/com/second/test/architecture/ProjectArchitectureTest.kt"))
            val same = runCapturing(project, listOf("scaffold", "--package", "com.second", "--katachi", "0.4.0", "--force", "--dry-run"), env = javaHome())
            same.err shouldContain fileUriOf(oldTest)
        }

        "カタログの katachi の版が --katachi と違えば、そのままだと知らせる（KATACHI-418）" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            val catalog = project.resolve("gradle/libs.versions.toml")
            catalog.createParentDirectories().writeText(
                """
                [versions]
                katachi = "0.3.0"

                [libraries]
                katachi = { module = "me.tbsten.katachi:katachi", version.ref = "katachi" }

                [plugins]
                katachi = { id = "me.tbsten.katachi", version.ref = "katachi" }
                """.trimIndent() + "\n",
            )

            val differs = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0", "--deps", "catalog", "--dry-run"), env = javaHome())
            val same = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.3.0", "--deps", "catalog", "--dry-run"), env = javaHome())

            differs.status shouldBe 0
            differs.err shouldContain "${fileUriOf(catalog)} の katachi（katachi）は 0.3.0 のままです。"
            differs.err shouldContain "0.4.0 には変わらず"
            same.err shouldNotContain "のままです"
        }

        "同じオプションが違う値で 2 回指定されたら、後ろを黙って選ばず 2 で止まる" {
            val project = gradleProjectWithToolchain(toolchain = 21)

            val run = runCapturing(project, listOf("scaffold", "--package", "a.b", "--package", "c.d", "--dry-run"), env = javaHome())

            run.status shouldBe 2
            run.err shouldContain "--package が違う値で 2 回指定されています（a.b と c.d）"
        }

        "--オプション=値 の形でも値を渡せる（KATACHI-418）" {
            val project = gradleProjectWithToolchain(toolchain = 21)

            val ok = runCapturing(project, listOf("scaffold", "--package=com.example", "--katachi=0.4.0", "--dry-run"), env = javaHome())
            val keyword = runCapturing(project, listOf("scaffold", "--package=com.example.when", "--katachi=0.4.0"), env = javaHome())
            val flag = runCapturing(project, listOf("scaffold", "--package", "com.example", "--dry-run=yes"), env = javaHome())
            val empty = runCapturing(project, listOf("scaffold", "--package="), env = javaHome())
            val lang = runCapturing(project, listOf("doctor", "--lang=en"), env = mapOf("PATH" to pathWithGit().toString()))

            ok.status shouldBe 0
            ok.out shouldContain "パッケージ:   com.example"
            keyword.status shouldBe 2
            keyword.err shouldContain "Kotlin の予約語（when）"
            flag.status shouldBe 2
            flag.err shouldContain "scaffold: 知らないオプションです: --dry-run=yes"
            empty.status shouldBe 2
            lang.out shouldContain "Everything this needs is available"
        }

        "--module-dir の置き場所に作り、次の test をその Gradle パスで案内する（KATACHI-420）" {
            val project = projectWithWorkdir("""{"meta": {}, "steps": []}""")
            project.resolve("build.gradle.kts").writeText("plugins {\n    kotlin(\"jvm\") version \"2.4.10\" apply false\n}\n")

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0", "--module-dir", "static-analysis/katachi"), env = javaHome())

            run.status shouldBe 0
            run.out shouldContain "次: ./gradlew :static-analysis:katachi:test\n"
            project.resolve("static-analysis/katachi/build.gradle.kts").readText() shouldContain "0.4.0"
            project.resolve("settings.gradle.kts").readText() shouldContain "include(\":static-analysis:katachi\")"
        }

        "--module-dir が無ければチェックリストの meta.moduleDir に作る（KATACHI-329）" {
            val project = projectWithWorkdir("""{"meta": {"moduleDir": "static-analysis/katachi"}, "steps": []}""")
            project.resolve("build.gradle.kts").writeText("plugins {\n    kotlin(\"jvm\") version \"2.4.10\" apply false\n}\n")

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome())

            run.status shouldBe 0
            run.out shouldContain "チェックリストの meta.moduleDir"
            run.out shouldContain "次: ./gradlew :static-analysis:katachi:test\n"
            project.resolve("settings.gradle.kts").readText() shouldContain "include(\":static-analysis:katachi\")"
        }
    }
})

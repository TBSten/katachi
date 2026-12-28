package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText

/** What `scaffold` writes: the check module, its include, its .gitignore and a build file without comments, and when it needs --force. */
class ScaffoldModuleSpec : FreeSpec({
    "scaffold" - {
        "検査用モジュールの build/ が無視されていなければ、モジュールの .gitignore に /build を書く" {
            val project = gradleProjectWithToolchain(toolchain = 21)

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome())

            run.status shouldBe 0
            project.resolve("architecture-test/.gitignore").readText() shouldBe "/build\n"
            run.out shouldContain "architecture-test/.gitignore （/build を追加）"
        }

        "依存の解決先がどこにも書かれていなければ、scaffold は 0 で終わる前に repositories を足すよう言う" {
            val project = gradleProjectWithToolchain(toolchain = 21)

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome())

            run.status shouldBe 0
            run.err shouldContain "no repositories are defined"
            run.err shouldContain "architecture-test/build.gradle.kts に repositories { mavenCentral() } を足してください"
        }

        "settings に dependencyResolutionManagement があれば、repositories の警告は出ない" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            project.resolve("settings.gradle.kts").writeText(
                "rootProject.name = \"p\"\ndependencyResolutionManagement {\n    repositories {\n        mavenCentral()\n    }\n}\n",
            )

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome())

            run.status shouldBe 0
            run.err shouldNotContain "no repositories are defined"
        }

        "build/ がすでに無視されていれば .gitignore を作らない" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            project.resolve(".gitignore").writeText("architecture-test/build\n")

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome())

            run.status shouldBe 0
            project.resolve("architecture-test/.gitignore").exists() shouldBe false
        }

        "git が build/ の行（ディレクトリの形）で無視していれば、まだ build が無くても .gitignore を作らない" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            ProcessBuilder("git", "init", "-q").directory(project.toFile()).start().waitFor() shouldBe 0
            project.resolve(".gitignore").writeText("build/\n")

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome())

            run.status shouldBe 0
            project.resolve("architecture-test/.gitignore").exists() shouldBe false
        }

        "検査用モジュールを作り、settings に include を足す" {
            val project = gradleProjectWithToolchain(toolchain = 21)

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome())

            run.status shouldBe 0
            run.out shouldContain "== 作成しました"
            run.out shouldContain "次: ./gradlew :architecture-test:test"
            val src = project.resolve("architecture-test/src/test/kotlin/com/example/test/architecture")
            src.resolve("ProjectArchitecture.kt").readText() shouldContain "package com.example.test.architecture"
            src.resolve("ProjectArchitectureTest.kt").readText() shouldContain "package com.example.test.architecture"
            project.resolve("architecture-test/build.gradle.kts").readText() shouldContain "0.4.0"
            project.resolve("settings.gradle.kts").readText() shouldContain "include(\":architecture-test\")"
        }

        "build.gradle.kts にコメントを書かない（KATACHI-357）" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            project.resolve("build.gradle.kts").writeText("plugins {\n    kotlin(\"jvm\") version \"2.3.20\" apply false\n}\n")

            runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome()).status shouldBe 0

            val build = project.resolve("architecture-test/build.gradle.kts").readText()
            build shouldContain "-Xcontext-parameters"
            build shouldNotContain "//"
        }

        "もう一度実行するには --force が要り、そのときも書きかけの ProjectArchitecture.kt は残して include も重ねない" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            val args = listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0")
            runCapturing(project, args, env = javaHome()).status shouldBe 0
            val architecture = project.resolve("architecture-test/src/test/kotlin/com/example/test/architecture/ProjectArchitecture.kt")
            architecture.writeText("// written by hand\n")

            val refused = runCapturing(project, args, env = javaHome())
            refused.status shouldBe 1
            refused.err shouldContain "architecture-test/ がすでに存在します。上書きするなら --force を付けてください。"

            val again = runCapturing(project, args + "--force", env = javaHome())

            again.status shouldBe 0
            again.out shouldContain "すでにあるので残しました: "
            architecture.readText() shouldBe "// written by hand\n"
            Regex(Regex.escape("include(\":architecture-test\")")).findAll(project.resolve("settings.gradle.kts").readText()).count() shouldBe 1
        }
    }
})

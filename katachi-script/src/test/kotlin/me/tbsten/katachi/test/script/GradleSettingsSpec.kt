package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.readText
import kotlin.io.path.writeText
import me.tbsten.katachi.script.internal.Dsl
import me.tbsten.katachi.script.internal.GradleFile
import me.tbsten.katachi.script.internal.OtherBuilds
import me.tbsten.katachi.script.internal.addSettingsInclude
import me.tbsten.katachi.script.internal.detectTestFramework
import me.tbsten.katachi.script.internal.includedBuildDirs
import me.tbsten.katachi.script.internal.includedProjectDirs
import me.tbsten.katachi.script.internal.settingsIncludeEnd

/** Reading and editing the user's settings: includes, included builds and the other builds in the repository, as the install kit's sh did. */
class GradleSettingsSpec : FreeSpec({
    "settingsIncludeEnd" - {
        "複数行の include は閉じ括弧の行で終わる" {
            settingsIncludeEnd(listOf("rootProject.name = \"x\"", "include(", "    \":a\",", "    \":b\",", ")", "dependencyResolutionManagement {", "}")) shouldBe 5
        }

        "Groovy の , で続く include は続きの行で終わる" {
            settingsIncludeEnd(listOf("include ':a',", "        ':b'", "")) shouldBe 2
        }

        "{ } の中の include と includeBuild は数えない" {
            settingsIncludeEnd(listOf("includeBuild(\"build-logic\")", "if (true) {", "    include(\":x\")", "}")) shouldBe 0
        }

        "閉じていない include は判定できない" {
            settingsIncludeEnd(listOf("include(", "    \":a\",")) shouldBe null
        }
    }

    "addSettingsInclude は最後の include の後ろに足す" {
        val root = createTempDirectory("katachi-gradle-")
        root.resolve("settings.gradle.kts").writeText("include(\":app\")\n\ndependencyResolutionManagement {\n}\n")
        addSettingsInclude(root, GradleFile("settings.gradle.kts", Dsl.KTS), ":architecture-test") shouldBe null
        root.resolve("settings.gradle.kts").readText() shouldBe "include(\":app\")\ninclude(\":architecture-test\")\n\ndependencyResolutionManagement {\n}\n"
    }

    "includeBuildDirs はリポジトリの外と . を除く" {
        val root = createTempDirectory("katachi-gradle-")
        root.resolve("settings.gradle.kts").writeText("includeBuild(\"build-logic\")\nincludeBuild(\"../outside\")\nincludeBuild(\"./tools/\") // includeBuild(\"commented\")\n")
        includedBuildDirs(root) shouldBe listOf("build-logic", "tools")
    }

    "includedProjectDirs（KATACHI-431）" - {
        "include の文字列をディレクトリにし、複数行の括弧の中も読む。コメントと includeBuild は数えない" {
            val root = createTempDirectory("katachi-gradle-")
            root.resolve("settings.gradle.kts").writeText(
                """
                rootProject.name = "p"
                includeBuild("build-logic")
                include(":app")
                include(":feature:home", "lib")
                include(
                    ":core:data",
                    ":core:ui", // include(":commented")
                )
                // include(":old")
                """.trimIndent(),
            )
            includedProjectDirs(root) shouldBe listOf("app", "feature/home", "lib", "core/data", "core/ui")
        }

        "Groovy の括弧なしは , で終わる行の次の行まで読む" {
            val root = createTempDirectory("katachi-gradle-")
            root.resolve("settings.gradle").writeText(
                """
                include ':app', ':feature:home',
                        ':lib'
                include 'tools'
                includeBuild 'build-logic'
                """.trimIndent(),
            )
            includedProjectDirs(root) shouldBe listOf("app", "feature/home", "lib", "tools")
        }
    }

    "projectDir を別のディレクトリに向けて取り込んだモジュールも、取り込んだものとして数える（KATACHI-441）" - {
        "Kotlin の file(\"dir\") と Groovy の new File(rootDir, 'dir') / file('dir')" {
            val root = createTempDirectory("katachi-gradle-")
            root.resolve("settings.gradle.kts").writeText(
                """
                include(":app")
                project(":app").projectDir = file("sample")
                """.trimIndent(),
            )
            includedProjectDirs(root) shouldBe listOf("app", "sample")
            root.resolve("settings.gradle").writeText(
                """
                include ':lib'
                project(':lib').projectDir = new File(rootDir, 'libs/core')
                project(':x').projectDir = file('tools/x')
                """.trimIndent(),
            )
            root.resolve("settings.gradle.kts").toFile().delete()
            includedProjectDirs(root) shouldBe listOf("lib", "libs/core", "tools/x")
        }
    }

    "OtherBuilds は settings を持つディレクトリのうち、buildSrc でも include も includeBuild もされていないものだけ（KATACHI-431）" {
        val root = createTempDirectory("katachi-gradle-")
        root.resolve("settings.gradle.kts").writeText(
            """
            includeBuild("build-logic")
            include(":tools:codegen")
            """.trimIndent(),
        )
        for (dir in listOf("build-logic", "buildSrc", "tools/codegen")) {
            root.resolve(dir).createDirectories().resolve("settings.gradle.kts").writeText("")
        }
        root.resolve("samples/demo").createDirectories().resolve("settings.gradle").writeText("")
        root.resolve("app").createDirectories()

        val otherBuilds = OtherBuilds(root)

        listOf("build-logic", "buildSrc", "tools/codegen", "samples/demo", "app").filter { root.resolve(it) in otherBuilds } shouldBe listOf("samples/demo")
        (root in otherBuilds) shouldBe false
    }

    "detectTestFramework は自分の settings を持つ別のビルドの io.kotest を数えず、include したプロジェクトの io.kotest は数える（KATACHI-431）" {
        val root = createTempDirectory("katachi-gradle-")
        root.resolve("settings.gradle.kts").writeText(
            """
            rootProject.name = "p"
            include(":app")
            """.trimIndent(),
        )
        val app = root.resolve("app").createDirectories().resolve("build.gradle.kts")
        app.writeText("dependencies { testImplementation(\"org.junit.jupiter:junit-jupiter:5.14.4\") }")
        root.resolve("samples/demo").createDirectories().resolve("settings.gradle.kts").writeText("rootProject.name = \"demo\"")
        root.resolve("samples/demo/build.gradle.kts").writeText("dependencies { testImplementation(\"io.kotest:kotest-runner-junit5:6.0.0\") }")

        detectTestFramework(root, "architecture-test") shouldBe ("junit5" to null)

        app.writeText("dependencies { testImplementation(\"io.kotest:kotest-runner-junit5:6.0.0\") }")

        detectTestFramework(root, "architecture-test") shouldBe ("kotest" to "app/build.gradle.kts")
    }
})

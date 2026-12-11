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
import me.tbsten.katachi.script.internal.fileUriOf

/** What `scaffold` reads from the user's build: the toolchain and the Kotlin version, also from buildSrc. */
class ScaffoldBuildDetectionSpec : FreeSpec({
    "scaffold" - {
        "toolchain は本体と includeBuild したビルドから読み、自分の settings を持つ別のビルド（samples/demo など）は読まない（KATACHI-431）" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            project.writeFile(
                "settings.gradle.kts",
                """
                rootProject.name = "p"
                includeBuild("build-logic")
                include(":app")
                """.trimIndent(),
            )
            project.writeFile("app/build.gradle.kts", "kotlin { jvmToolchain(17) }")
            project.writeFile("build-logic/settings.gradle.kts", "rootProject.name = \"build-logic\"")
            project.writeFile("build-logic/src/main/kotlin/JvmConventions.kt", "fun Project.configureJvm() = kotlinExtension.jvmToolchain(21)")
            project.writeFile("samples/demo/settings.gradle.kts", "rootProject.name = \"demo\"")
            project.writeFile("samples/demo/build.gradle.kts", "kotlin { jvmToolchain(25) }")

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome())

            run.status shouldBe 0
            run.out shouldContain "JVM toolchain: 21（build-logic/src/main/kotlin/JvmConventions.kt の設定から）"
            project.resolve("architecture-test/build.gradle.kts").readText() shouldContain "jvmToolchain(21)"
        }

        "検出した Kotlin が古ければ読んだファイルと --kotlin を添えて止まり、--kotlin で渡したバージョンにはファイルを添えない（KATACHI-431）" {
            val project = gradleProjectWithToolchain(toolchain = 21, kotlin = "1.9.10")
            val args = listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0")

            val detected = runCapturing(project, args, env = javaHome())
            val given = runCapturing(project, args + listOf("--kotlin", "2.1.0"), env = javaHome())

            detected.status shouldBe 1
            detected.err shouldContain "このプロジェクトの Kotlin は 1.9.10 です（${fileUriOf(project.resolve("build.gradle.kts"))} から読みました）。"
            detected.err shouldContain "scaffold に --kotlin <バージョン> を付けて"
            given.status shouldBe 1
            given.err shouldContain "このプロジェクトの Kotlin は 2.1.0 です。katachi は Kotlin 2.2 以降が要ります"
            given.err shouldNotContain "から読みました"
            project.resolve("architecture-test").exists() shouldBe false
        }

        "buildSrc が embeddedKotlin や複数行の implementation で Kotlin プラグインを持っていれば、ルートに apply false を足さない（KATACHI-420）" {
            val dependencies = listOf(
                """implementation(embeddedKotlin("gradle-plugin"))""",
                """
                implementation(
                        "org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.21",
                    )
                """.trimIndent(),
            )
            for (dependency in dependencies) {
                val project = gradleProjectWithToolchain(toolchain = 21)
                project.resolve("build.gradle.kts").writeText("// root\n")
                project.withBuildSrcDependency(dependency)

                val args = listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0", "--kotlin", "2.3.21")
                val run = runCapturing(project, args, env = javaHome())

                run.status shouldBe 0
                project.resolve("build.gradle.kts").readText() shouldBe "// root\n"
                project.resolve("architecture-test/build.gradle.kts").readText() shouldNotContain "version \"2.3.21\""
            }
        }

        "buildSrc が embeddedKotlin を使っていて Kotlin のバージョンを検出できなければ、どこで見られるかを添えて止まる（KATACHI-420）" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            project.resolve("build.gradle.kts").writeText("// root\n")
            project.withBuildSrcDependency("""implementation(embeddedKotlin("gradle-plugin"))""")

            val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0"), env = javaHome())

            run.status shouldBe 1
            run.err shouldContain "Gradle に同梱の Kotlin（embeddedKotlin）"
            run.err shouldContain "./gradlew --version"
            project.resolve("architecture-test").exists() shouldBe false
        }
    }
})

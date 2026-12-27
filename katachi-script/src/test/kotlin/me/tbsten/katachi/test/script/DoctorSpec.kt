package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.script.internal.fileUriOf

/** `doctor`: what it reports when everything is there, and what it warns about or stops on (KATACHI-266). */
class DoctorSpec : FreeSpec({
    "doctor" - {
        "そろっていれば版と Kotlin を出して 0" {
            val project = gradleProjectWithToolchain(toolchain = 21)

            val run = runCapturing(project, listOf("doctor"), env = mapOf("PATH" to pathWithGit().toString()))

            run.status shouldBe 0
            run.out shouldContain "必要なものはそろっています（katachi "
            run.out shouldContain "Kotlin: 2.4.10（${fileUriOf(project.resolve("build.gradle.kts"))} から）"
            run.err shouldNotContain "git:"
        }

        "Kotlin が古ければ 1 行目で対応が要ると言い、Kotlin の行も出す" {
            val project = gradleProjectWithToolchain(toolchain = 21, kotlin = "1.9.10")

            val run = runCapturing(project, listOf("doctor"), env = mapOf("PATH" to pathWithGit().toString()))

            // 見出しが「対応が必要」なら、CI が終了コードだけを見ても分かる（scaffold も同じ状態で 1 で止まる）
            run.status shouldBe 1
            run.out.lineSequence().first() shouldContain "対応が必要なものがあります（katachi "
            run.out shouldNotContain "必要なものはそろっています"
            run.out shouldContain "Kotlin: 1.9.10（古すぎます。${fileUriOf(project.resolve("build.gradle.kts"))} から）"
            run.err shouldContain "Kotlin は 1.9.10 です"
        }

        "Gradle のルートでない場所で動かしたら、Kotlin を確かめていないと言う" {
            val project = gradleProjectWithToolchain(toolchain = 21, kotlin = "1.9.10")
            val sub = project.resolve("src/main").also { it.toFile().mkdirs() }

            val run = runCapturing(sub, listOf("doctor"), env = mapOf("PATH" to pathWithGit().toString()))

            run.out shouldContain "Gradle のプロジェクトのルート（settings.gradle.kts のある場所）ではないため、Kotlin のバージョンは確かめていません"
        }

        "Kotlin が古いときの案内は、読んだファイルを出し、--kotlin で実際のバージョンを渡せると添える（KATACHI-431）" {
            val project = gradleProjectWithToolchain(toolchain = 21, kotlin = "1.9.10")
            val build = fileUriOf(project.resolve("build.gradle.kts"))

            val ja = runCapturing(project, listOf("doctor"), env = mapOf("PATH" to pathWithGit().toString()))
            val en = runCapturing(project, listOf("doctor", "--lang", "en"), env = mapOf("PATH" to pathWithGit().toString()))

            ja.err shouldContain "このプロジェクトの Kotlin は 1.9.10 です（$build から読みました）。"
            ja.err shouldContain "Kotlin は上げずに、scaffold に --kotlin <バージョン> を付けて実際のバージョンを渡してください。"
            en.out shouldContain "Kotlin: 1.9.10 (too old; from $build )"
            en.err shouldContain "This project uses Kotlin 1.9.10 (read from $build )."
            en.err shouldContain "pass the actual version to scaffold with --kotlin <version> instead of upgrading Kotlin."
        }

        "Kotlin のバージョンは、自分の settings を持つ別のビルド（examples/demo など）からは読まない（KATACHI-431）" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            project.writeFile(
                "settings.gradle.kts",
                """
                rootProject.name = "p"
                include(":server")
                """.trimIndent(),
            )
            project.writeFile("build.gradle.kts", "// root")
            project.writeFile("server/build.gradle.kts", "plugins { kotlin(\"jvm\") version \"2.3.20\" }")
            project.writeFile("examples/demo/settings.gradle.kts", "rootProject.name = \"demo\"")
            project.writeFile("examples/demo/build.gradle.kts", "plugins { kotlin(\"jvm\") version \"2.1.21\" }")

            val run = runCapturing(project, listOf("doctor"), env = mapOf("PATH" to pathWithGit().toString()))

            run.status shouldBe 0
            run.out.lineSequence().first() shouldContain "必要なものはそろっています（katachi "
            run.out shouldContain "Kotlin: 2.3.20（${fileUriOf(project.resolve("server/build.gradle.kts"))} から）"
            run.err shouldNotContain "2.1.21"
        }

        "git が無ければ入れ方を添えて警告し、止めはしない" {
            val run = runCapturing(gradleProjectWithToolchain(toolchain = 21), listOf("doctor"), env = mapOf("PATH" to ""))
            run.status shouldBe 0
            run.err shouldContain "次のコマンドが見つかりません。無くても進めますが、あったほうが確実です:\n    - git: macOS: xcode-select --install"
        }

        "Gradle を動かす JDK が古ければ止まる" {
            val run = runCapturing(gradleProjectWithToolchain(toolchain = 11), listOf("doctor"), env = mapOf("PATH" to pathWithGit().toString()))
            run.status shouldBe 1
            run.err shouldContain "Gradle を動かす JDK が 11 です（gradle/gradle-daemon-jvm.properties の toolchainVersion）。"
        }

        "--lang en で英語にし、知らないオプションは止まる" {
            val project = gradleProjectWithToolchain(toolchain = 21)
            runCapturing(project, listOf("doctor", "--lang", "en"), env = mapOf("PATH" to pathWithGit().toString())).out shouldContain
                "Everything this needs is available (katachi "
            runCapturing(project, listOf("doctor", "--fast")).err shouldContain "doctor: 知らないオプションです: --fast"
        }
    }
})

package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText

/** `lint`: how it starts, which definition it reads and how it stops when it cannot read one (KATACHI-485). It never fails on what it finds. */
class LintCommandSpec : FreeSpec({
    "定義のディレクトリが無ければ scaffold を案内して止まる（Gradle は起動しない）" {
        val run = runCapturing(createTempDirectory("katachi-project-"), listOf("lint"))
        run.status shouldBe 1
        run.err shouldContain "定義のディレクトリがありません"
        run.err shouldContain "architecture-test/src/test/kotlin"
    }

    "知らないオプションと余分な引数は、Gradle を起動する前に使い方の誤り（2）で止まる" {
        val project = gradleProject("CleanRole.kt" to "// Clean")
        for (argument in listOf("--bogus", "extra")) {
            val run = runCapturing(project, listOf("lint", argument))
            run.status shouldBe 2
            run.err shouldContain "[x] lint: 知らないオプションです: $argument"
            run.out shouldNotContain "Role の点検"
        }
        val en = runCapturing(project, listOf("lint", "--bogus"), env = mapOf("KATACHI_LANG" to "en"))
        en.status shouldBe 2
        en.err shouldContain "[x] lint: unknown option: --bogus"
        // A usage error wins over a missing definition (1).
        runCapturing(createTempDirectory("katachi-project-"), listOf("lint", "--bogus")).status shouldBe 2
    }

    "--help は引数として読まずに使い方を出す" {
        val run = runCapturing(createTempDirectory("katachi-project-"), listOf("lint", "--help"))
        run.status shouldBe 0
        run.out shouldContain "katachi lint"
        run.out shouldContain "小文字で始まる Role・group の名前"
        run.out shouldContain "./gradlew で定義を評価する"
    }

    "プロジェクトの gradlew で、検査用モジュールの katachiInternalDefinitionJson を静かに回す" {
        val project = gradleProject("CleanRole.kt" to "// Clean")
        val gradle = FakeGradle(json = definitionJson(roles = listOf(roleJson("Clean", "CleanRole.kt", layout = listOf(layoutFile("src/main/Clean.kt"))))))
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.status shouldBe 0
        val call = gradle.calls.single()
        call.root shouldBe project
        call.arguments shouldBe listOf("-q", "--console=plain", ":architecture-test:katachiInternalDefinitionJson")
        run.err shouldContain "定義を Gradle で評価しています"
    }

    "init が記録した moduleDir と言語で、その検査用モジュールのタスクを回す" {
        val project = createTempDirectory("katachi-project-")
        Files.createFile(project.resolve("gradlew"))
        project.resolve("static-analysis/katachi/src/test/kotlin").createDirectories().resolve("MixedRole.kt").writeText("// Mixed")
        val workdir = workdirWith(
            """{"meta": {"projectRoot": "$project", "moduleDir": "static-analysis/katachi"}, "preferences": {}, "steps": []}""",
            lang = "en",
        )
        val gradle = FakeGradle(
            moduleDir = "static-analysis/katachi",
            json = definitionJson(roles = listOf(roleJson("Mixed", "MixedRole.kt", layout = listOf(layoutFile("README.md"), layoutFile("LICENSE"))))),
        )
        val run = runCapturing(project, listOf("lint"), env = mapOf("KATACHI_WORKDIR" to workdir.toString()), gradle = gradle)
        run.status shouldBe 0
        gradle.calls.single().arguments[2] shouldBe ":static-analysis:katachi:katachiInternalDefinitionJson"
        run.out shouldContain "Roles that seem to hold files of different kinds: 1 (1 scanned)."
        run.out shouldContain "static-analysis/katachi/src/test/kotlin"
    }

    "--module-dir の定義を読む。チェックリストが無くても、meta.moduleDir と違っても（KATACHI-420）" {
        val project = createTempDirectory("katachi-project-")
        Files.createFile(project.resolve("gradlew"))
        project.resolve("static-analysis/katachi/src/test/kotlin").createDirectories().resolve("MixedRole.kt").writeText("// Mixed")
        val recordingOther = workdirWith("""{"meta": {"projectRoot": "$project", "moduleDir": "static-analysis/old"}, "steps": []}""")

        for (env in listOf(emptyMap(), mapOf("KATACHI_WORKDIR" to recordingOther.toString()))) {
            val gradle = FakeGradle(
                moduleDir = "static-analysis/katachi",
                json = definitionJson(roles = listOf(roleJson("Mixed", "MixedRole.kt", layout = listOf(layoutFile("README.md"), layoutFile("LICENSE"))))),
            )
            val run = runCapturing(project, listOf("lint", "--module-dir", "static-analysis/katachi"), env = env, gradle = gradle)

            run.status shouldBe 0
            run.out shouldContain "種類の違うファイルを1つの Role に抱えていそうなものが 1 件あります（1 件を走査）。"
            run.out shouldContain "定義: file://${project.resolve("static-analysis/katachi/src/test/kotlin")}"
        }
    }

    "定義のディレクトリが無ければ、--module-dir でも指定できると言って 1 で止まる" {
        val run = runCapturing(createTempDirectory("katachi-project-"), listOf("lint"))

        run.status shouldBe 1
        run.err shouldContain "違うなら --module-dir <パス> で指定するか、チェックリストの meta.moduleDir を直す"
    }

    "定義がコンパイルできなければ、点検せずコンパイルエラーを出して 1 で止まる" {
        val project = gradleProject("BrokenRole.kt" to "// Broken")
        val errors = (1..12).joinToString("\n") { "e: file:///p/architecture-test/src/test/kotlin/BrokenRole.kt:$it:5 Unresolved reference 'x$it'." }
        val run = runCapturing(project, listOf("lint"), gradle = FakeGradle(status = 1, failure = "> Task :architecture-test:compileTestKotlin FAILED\n$errors\n\nFAILURE: Build failed"))

        run.status shouldBe 1
        run.err shouldContain "[x] lint: 定義を Gradle で評価できなかったので、点検していません"
        run.err shouldContain "終了コード 1"
        run.err shouldContain "コンパイルエラー（12 件）:"
        run.err shouldContain "BrokenRole.kt:1:5 Unresolved reference 'x1'."
        run.err shouldContain "ほか 2 件"
        run.err shouldContain "定義を直してから、もう一度 katachi lint を実行してください。"
        run.out shouldNotContain "Role の点検"
    }

    "コンパイルエラーの行が無い失敗は、Gradle の出力の末尾を出す" {
        val project = gradleProject("CleanRole.kt" to "// Clean")
        val run = runCapturing(project, listOf("lint"), gradle = FakeGradle(status = 1, failure = (1..30).joinToString("\n") { "line $it" }), env = mapOf("KATACHI_LANG" to "en"))

        run.status shouldBe 1
        run.err shouldContain "the definition could not be evaluated by Gradle, so nothing was checked"
        run.err shouldContain "The end of Gradle's output:"
        run.err shouldContain "line 30"
        run.err shouldNotContain "line 15\n"
    }

    "検査用モジュールに katachiInternalDefinitionJson が無ければ、プラグインを案内して 1 で止まる" {
        val project = gradleProject("CleanRole.kt" to "// Clean")
        val failure = "* What went wrong:\nCannot locate tasks that match ':architecture-test:katachiInternalDefinitionJson' as task " +
            "'katachiInternalDefinitionJson' not found in project ':architecture-test'."
        val run = runCapturing(project, listOf("lint"), gradle = FakeGradle(status = 1, failure = failure))

        run.status shouldBe 1
        run.err shouldContain "[x] lint: :architecture-test に katachiInternalDefinitionJson のタスクがありません"
        run.err shouldContain "me.tbsten.katachi"
    }

    "gradlew が無ければ、Gradle を起動せずに言って 1 で止まる" {
        val project = createTempDirectory("katachi-project-")
        project.resolve("architecture-test/src/test/kotlin").createDirectories().resolve("CleanRole.kt").writeText("// Clean")
        val run = runCapturing(project, listOf("lint"))

        run.status shouldBe 1
        run.err shouldContain "[x] lint: プロジェクトのルートに gradlew がありません"
    }

    "Gradle が成功しても、今回の実行で書かれた JSON でなければ読まない（前回の JSON が残っているとき）" {
        val project = gradleProject("CleanRole.kt" to "// Clean")
        val old = project.resolve("architecture-test/build/katachi/internalDefinitionJson/definition.json")
        old.parent.createDirectories()
        old.writeText(definitionJson(roles = listOf(roleJson("Clean", "CleanRole.kt", layout = listOf(layoutFile("README.md"), layoutFile("LICENSE"))))))
        Files.setLastModifiedTime(old, FileTime.fromMillis(System.currentTimeMillis() - 3_600_000))

        val run = runCapturing(project, listOf("lint"), gradle = FakeGradle(write = false))

        run.status shouldBe 1
        run.err shouldContain "Gradle が書いた定義の JSON を読めませんでした"
        run.out shouldNotContain "Role の点検"
    }

    "この katachi コマンドが読めない新しい版の JSON は、更新を案内して 1 で止まる" {
        val project = gradleProject("CleanRole.kt" to "// Clean")
        val run = runCapturing(project, listOf("lint"), gradle = FakeGradle(json = definitionJson(schemaVersion = 2)))

        run.status shouldBe 1
        run.err shouldContain "schemaVersion 2"
        run.err shouldContain "katachi コマンドを更新してください"
    }

    "壊れた JSON は読めなかったと言って 1 で止まる" {
        val project = gradleProject("CleanRole.kt" to "// Clean")
        val run = runCapturing(project, listOf("lint"), gradle = FakeGradle(json = """{"schemaVersion": 1, "groups": []}"""))

        run.status shouldBe 1
        run.err shouldContain "Gradle が書いた定義の JSON を読めませんでした"
        run.err shouldContain "\"roles\" is missing"
    }
})

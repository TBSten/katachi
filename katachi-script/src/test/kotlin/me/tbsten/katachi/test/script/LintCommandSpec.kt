package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.nio.file.Path
import kotlin.io.path.createTempDirectory

/** `KATACHI_WORKDIR` pointing at a working directory whose check list records [project] and [preferences]. */
private fun preferences(project: Path, preferences: String): Map<String, String> {
    val workdir = workdirWith("""{"meta": {"projectRoot": "$project"}, "preferences": {$preferences}, "steps": []}""")
    return mapOf("KATACHI_WORKDIR" to workdir.toString())
}

/** `lint`: the Role check of the guide's step 3, read from the definition as Gradle evaluated it (KATACHI-485). It never fails on what it finds. */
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

    "気になる Role が無ければ点検した件数だけを出す" {
        val project = gradleProject("CleanRole.kt" to "// Clean")
        val gradle = FakeGradle(json = definitionJson(roles = listOf(roleJson("Clean", "CleanRole.kt", layout = listOf(layoutFile("src/main/Clean.kt"))))))
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.status shouldBe 0
        run.out shouldContain "Role の点検: 種類の違うファイルを抱えていそうな Role は見つかりませんでした（1 件を走査）。"
    }

    "ソースにどう書いてあっても、評価した定義にある Role だけを数える（日本語のテスト名は Role ではない）" {
        val project = gradleProject(
            "ArchitectureSpec.kt" to """
                class ArchitectureSpec : FreeSpec({
                    "検査用のモジュールが読める" { }
                    "Ghost".role { layout { "README.md".file(); "build.gradle.kts".file() } }
                })
            """.trimIndent(),
            "CleanRole.kt" to "// Clean",
        )
        val gradle = FakeGradle(json = definitionJson(roles = listOf(roleJson("Clean", "CleanRole.kt", layout = listOf(layoutFile("src/main/Clean.kt"))))))
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.out shouldContain "（1 件を走査）"
        run.out shouldNotContain "Ghost"
    }

    "Role の中に直書きした ktFileContent・fileConstraint・konsist・konture を、長さによらず呼び出しごとに指摘する（KATACHI-486）" {
        val project = gradleProject(
            "InlineRole.kt" to """
                val inline = "Inline".role {
                    ktFileContent { }
                    fileConstraint("no http") {
                        a()
                        b()
                        c()
                        d()
                        e()
                    }
                    konsist {
                        "x".konsist { }
                    }
                    konture { }
                }
            """.trimIndent(),
        )
        val gradle = FakeGradle(json = definitionJson(roles = listOf(roleJson("Inline", "InlineRole.kt", constraints = 4))))
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.status shouldBe 0
        run.out shouldContain "Role の中に制約（ktFileContent・fileConstraint・konsist・konture）を直書きしているものが 1 件あります。"
        run.out shouldContain
            "InlineRole.kt:1 Role \"Inline\"（ktFileContent（2 行目）, fileConstraint（3 行目）, konsist（10 行目）, konture（13 行目））"
        run.out shouldContain "private fun RoleScope.<role>KtFileContent()"
    }

    "切り出した制約は直書きに数えない（Role の下に置いても、別のファイルでも）（KATACHI-486）" {
        val project = gradleProject(
            "BuildRole.kt" to """
                val build = "Build".role {
                    buildKtFileContent()
                    noHttp()
                    layout {
                        "build.gradle.kts".file()
                    }
                }

                private fun RoleScope.buildKtFileContent() = ktFileContent { }

                private fun RoleScope.noHttp() = fileConstraint("no http") { }
            """.trimIndent(),
        )
        val gradle = FakeGradle(
            json = definitionJson(roles = listOf(roleJson("Build", "BuildRole.kt", layout = listOf(layoutFile("build.gradle.kts")), constraints = 2))),
        )
        val run = runCapturing(project, listOf("lint"), gradle = gradle, env = preferences(project, "\"oneRolePerFile\": \"no\""))
        run.out shouldNotContain "直書き"
    }

    "layout の中と、ほかの Role の中の制約は、その Role の直書きに数えない（KATACHI-486）" {
        val project = gradleProject(
            "Roles.kt" to """
                val outer = "Outer".role {
                    layout { }
                    layout { "x".file() }
                }
                val other = "Other".role {
                    ktFileContent { }
                }
            """.trimIndent(),
        )
        val gradle = FakeGradle(
            json = definitionJson(
                roles = listOf(
                    roleJson("Outer", "Roles.kt", line = 1, layout = listOf(layoutFile("x"))),
                    roleJson("Other", "Roles.kt", line = 5, constraints = 1),
                ),
            ),
        )
        val run = runCapturing(project, listOf("lint"), gradle = gradle, env = preferences(project, "\"oneRolePerFile\": \"no\""))
        run.out shouldContain "直書きしているものが 1 件あります。"
        run.out shouldContain "Roles.kt:5 Role \"Other\"（ktFileContent（6 行目））"
        run.out shouldNotContain "Role \"Outer\"（ktFileContent"
    }

    "直書きの制約の指摘は英語でも出て、失敗にはしない（KATACHI-486）" {
        val project = gradleProject("InlineRole.kt" to "val inline = \"Inline\".role {\n    ktFileContent { }\n}")
        val gradle = FakeGradle(json = definitionJson(roles = listOf(roleJson("Inline", "InlineRole.kt", constraints = 1))))
        val run = runCapturing(project, listOf("lint"), gradle = gradle, env = mapOf("KATACHI_LANG" to "en"))
        run.status shouldBe 0
        run.out shouldContain "Roles with a constraint written inline (ktFileContent, fileConstraint, konsist, konture): 1."
        run.out shouldContain "InlineRole.kt:1 Role \"Inline\" (ktFileContent (line 2))"
    }

    "ソースが読めない・Role の呼び出しが見つからないときは、直書きの指摘を出さずに止まらない（KATACHI-486）" {
        val project = gradleProject("Broken.kt" to "val x = \"Broken\".role { ktFileContent {")
        val gradle = FakeGradle(json = definitionJson(roles = listOf(roleJson("Broken", "Broken.kt", line = 40))))
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.status shouldBe 0
    }
})

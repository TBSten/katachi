package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

/** `lint` on the kinds of files a Role holds: Gradle files, main and test sources, tool settings (KATACHI-485). */
class LintFileKindsSpec : FreeSpec({
    "定義のディレクトリに無いファイルで宣言された Role と、gradle() が宣言した Role は点検しない" {
        val project = gradleProject("CleanRole.kt" to "// Clean")
        val gradle = FakeGradle(
            json = definitionJson(
                groups = listOf(groupJson("Gradle", "CleanRole.kt", declaredByGradle = true)),
                roles = listOf(
                    roleJson("Clean", "CleanRole.kt", layout = listOf(layoutFile("src/main/Clean.kt"))),
                    roleJson("BuildScript", "CleanRole.kt", groupPath = listOf("Gradle"), layout = listOf(layoutFile("build.gradle.kts")), constraints = 1, declaredByGradle = true),
                    roleJson("FromAnotherBuild", "SharedRole.kt", layout = listOf(layoutFile("README.md"), layoutFile("build.gradle.kts"))),
                    roleJson("NoSite", null, layout = listOf(layoutFile("README.md"), layoutFile("build.gradle.kts"))),
                ),
            ),
        )
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.out shouldContain "（1 件を走査）"
        run.out shouldNotContain "Gradle のファイルを手書き"
        run.out shouldNotContain "分けていないファイル"
    }

    "declaredByGradle を書かない古い版の JSON でも、gradle() の Role と group を点検しない" {
        val project = gradleProject("CleanRole.kt" to "// Clean", "GradleGroup.kt" to "// gradle()")
        val gradle = FakeGradle(
            json = definitionJson(
                groups = listOf(
                    groupJson("Gradle", "GradleGroup.kt", line = 6, declaredByGradle = null),
                    groupJson("GradleWrapper", "GradleGroup.kt", line = 6, path = listOf("Gradle", "GradleWrapper"), declaredByGradle = null),
                ),
                roles = listOf(
                    roleJson("Clean", "CleanRole.kt", layout = listOf(layoutFile("src/main/Clean.kt"))),
                    roleJson("BuildScript", "GradleGroup.kt", line = 6, groupPath = listOf("Gradle"), layout = listOf(layoutFile("build.gradle.kts")), declaredByGradle = null),
                    roleJson("LauncherScript", "GradleGroup.kt", line = 6, groupPath = listOf("Gradle", "GradleWrapper"), layout = listOf(layoutFile("gradlew")), declaredByGradle = null),
                ),
            ),
        )
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.out shouldContain "（1 件を走査）"
    }

    "種類の違うファイルを抱える Role と、手書きで宣言した Gradle のファイルを指摘し、失敗にはしない" {
        val project = gradleProject("MixedRole.kt" to "// Mixed")
        val gradle = FakeGradle(
            json = definitionJson(roles = listOf(roleJson("Mixed", "MixedRole.kt", layout = listOf(layoutFile("README.md"), layoutFile("build.gradle.kts"))))),
        )
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.status shouldBe 0
        run.out shouldContain "種類の違うファイルを1つの Role に抱えていそうなものが 1 件あります（1 件を走査）。"
        run.out shouldContain "MixedRole.kt:1 Role \"Mixed\""
        run.out shouldContain "種類の違うファイルが同居しています: README（README.md） / build.gradle(.kts)（build.gradle.kts）"
        run.out shouldContain "Gradle のファイルを手書きの Role で宣言しています（Role: Mixed）。"
        run.out shouldNotContain "テキストの素朴な走査"
    }

    "制約を付けた Role の Gradle のファイルは、移す先の hook を名指しする" {
        val project = gradleProject("BuildRole.kt" to "// Build")
        val gradle = FakeGradle(json = definitionJson(roles = listOf(roleJson("Build", "BuildRole.kt", layout = listOf(layoutFile("build.gradle.kts")), constraints = 1))))
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.status shouldBe 0
        run.out shouldContain "Gradle のファイルを手書きの Role で宣言し、その Role に制約を付けています:"
        run.out shouldContain "Role \"Build\"（build.gradle.kts → gradle { buildScript { } }）"
        run.out shouldNotContain "Gradle のファイルを手書きの Role で宣言しています（Role:"
    }

    "buildSrc の Gradle のファイルは gradle() の対象外なので数えない" {
        val project = gradleProject("BuildSrcRole.kt" to "// BuildSrc")
        val gradle = FakeGradle(json = definitionJson(roles = listOf(roleJson("BuildSrcScript", "BuildSrcRole.kt", layout = listOf(layoutFile("buildSrc/build.gradle.kts"))))))
        runCapturing(project, listOf("lint"), gradle = gradle).out shouldNotContain "Gradle のファイルを手書きの Role"
    }

    "本体とテストのファイルを同じ Role で宣言していれば指摘する" {
        val project = gradleProject("RepositoryRole.kt" to "// Repository")
        val gradle = FakeGradle(
            json = definitionJson(
                roles = listOf(roleJson("Repository", "RepositoryRole.kt", layout = listOf(layoutFile("src/main/Repository.kt"), layoutFile("src/test/RepositoryTest.kt")))),
            ),
        )
        runCapturing(project, listOf("lint"), gradle = gradle).out shouldContain "本体（main）とテスト（test）のファイルを同じ Role で宣言しています"
    }

    "ツールごとの設定ディレクトリを anyFile() でまとめていれば指摘する" {
        val project = gradleProject("ToolConfigRole.kt" to "// ToolConfig")
        val gradle = FakeGradle(
            json = definitionJson(roles = listOf(roleJson("ToolConfig", "ToolConfigRole.kt", layout = listOf(layoutAnyFile(".github"), layoutAnyFile(".idea"))))),
        )
        runCapturing(project, listOf("lint"), gradle = gradle).out shouldContain
            "ツールごとの設定ディレクトリを anyFile() / ignore() でまとめています: .github, .idea"
    }

    "module { } が足す行（synthetic）は、ファイルの種類にも置き場所にも数えない" {
        val project = gradleProject("ModuleRole.kt" to "// Module")
        val gradle = FakeGradle(
            json = definitionJson(
                roles = listOf(
                    roleJson(
                        "ModuleRole",
                        "ModuleRole.kt",
                        layout = listOf(layoutFile("src/main/Module.kt"), JsonEntry("src/test", kind = "AnyFile", synthetic = true), JsonEntry("README.md", synthetic = true)),
                    ),
                ),
            ),
        )
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.out shouldContain "（1 件を走査）"
        run.out shouldNotContain "本体（main）とテスト（test）"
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
})

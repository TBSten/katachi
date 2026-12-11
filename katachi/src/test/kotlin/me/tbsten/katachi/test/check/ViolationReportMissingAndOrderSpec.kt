package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import me.tbsten.katachi.check.MissingFile
import me.tbsten.katachi.check.UnexpectedDirectory
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.dsl.kotlin.ktFile

private fun List<Violation>.suggestedRoleLines(): List<String> =
    report().lines().map { it.trim() }.filter { it.endsWith(".role {") }

/** Role names in the DSL snippet, missing files, the cut-off and the order of kinds in the violation report. */
class ViolationReportMissingAndOrderSpec : FreeSpec({
    "DSL 断片の Role 名" - {
        "gradle() の group と同じ名前は避け、先頭の点を Dot にして区別する" {
            architectureOf { gradle(requireWrapper = false) }
                .validate(repositoryOf { ".gradle" { "file-system.probe"() } })
                .suggestedRoleLines() shouldBe listOf("\"DotGradle\".role {")
        }

        "ルートの Role と同じ名前は避け、親のディレクトリ名を前に足す" {
            architectureOf {
                "Model".role { layout { "model" / "*".ktFile() } }
                "Docs".role { layout { "xdocs" / "index.md".file() } }
            }.validate(repositoryOf { "xdocs" { "index.md"(); "model" { "User.md"() } } })
                .suggestedRoleLines() shouldBe listOf("\"XdocsModel\".role {")
        }

        "親のディレクトリ名を足した名前も埋まっていれば番号を付ける" {
            architectureOf {
                "Model".role { layout { "model" / "*".ktFile() } }
                "XdocsModel".role { layout { "xdocs" / "index.md".file() } }
            }.validate(repositoryOf { "xdocs" { "index.md"(); "model" { "User.md"() } } })
                .suggestedRoleLines() shouldBe listOf("\"XdocsModel2\".role {")
        }

        "1 つの報告の中で先に勧めた名前も避ける" {
            architectureOf {
                "App".role { layout { "app" / "Main".ktFile() } }
                "Lib".role { layout { "lib" / "Lib".ktFile() } }
            }.validate(repositoryOf { "app" { "Main.kt"(); "Util.kt"() }; "lib" { "Lib.kt"(); "Util.kt"() } })
                .suggestedRoleLines() shouldBe listOf("\"Util\".role {", "\"LibUtil\".role {")
        }

        "大文字小文字だけ違う名前は同じ名前として避ける (KATACHI-443)" {
            architectureOf { "UseCase".role { layout { "usecase" / "*".ktFile() } } }
                .validate(repositoryOf { "usecase" { "A.kt"() }; "other" { "Usecase.kt"() } })
                .suggestedRoleLines() shouldBe listOf("\"Other\".role {")
        }

        "docs の根のページ README と重なる名前は避ける (KATACHI-443)" {
            architectureOf { "App".role { layout { "app" / "Main".ktFile() } } }
                .validate(repositoryOf { "app" { "Main.kt"() }; "readme" { "a.txt"() } })
                .suggestedRoleLines() shouldBe listOf("\"Readme2\".role {")
        }

        "group の中の Role とは名前が重ならないので避けない" {
            layoutArchitecture(group = "App", role = "Util") { "app" / "Main".ktFile() }
                .validate(repositoryOf { "app" { "Main.kt"(); "Util.kt"() } })
                .suggestedRoleLines() shouldBe listOf("\"Util\".role {")
        }

        "勧めた断片をそのまま貼った定義は読み込めて違反が無くなる" {
            val repository = repositoryOf { ".gradle" { "file-system.probe"() } }
            val suggested = architectureOf { gradle(requireWrapper = false) }
                .validate(repository)
                .filterIsInstance<UnexpectedDirectory>()
                .map { it.suggestedRole }

            suggested shouldBe listOf("DotGradle")
            architectureOf {
                gradle(requireWrapper = false)
                for (name in suggested.filterNotNull()) name.role { layout { ".gradle".ignore() } }
            }.validate(repository) shouldBe emptyList()
        }
    }

    "Missing なファイル" - {
        "まだ作られていないという中立なトーンで宣言位置つきに出る" {
            val violations = layoutArchitecture(group = "tool", role = "VersionCatalog") {
                "gradle" / "libs.versions.toml".file()
            }.validate(repositoryOf { })

            val declaredAt = violations.filterIsInstance<MissingFile>().single().declaredAt
            declaredAt.fileName shouldBe "ViolationReportMissingAndOrderSpec.kt"

            violations.report() shouldBe
                """
                Katachi check failed: 1 violation (Missing: 1)

                [MissingFile] gradle/libs.versions.toml
                  No file has been created yet for role tool.VersionCatalog.
                  Declared at: $declaredAt

                  How to fix:
                    - If it is not implemented yet, this error is expected
                    - If it is no longer needed, remove the declaration at $declaredAt
                """.trimIndent()
        }
    }

    "打ち切り" - {
        val definition = layoutArchitecture { ".gitignore".file() }
        val tree = repositoryOf {
            ".gitignore"()
            repeat(12) { index -> "note-$index.md"() }
        }

        "11件以上あると既定では先頭10件だけが出てサマリ行は全件数を示す" {
            val report = definition.validate(tree).report()

            report shouldStartWith "Katachi check failed: 12 violations (Unexpected: 12)\n"
            report.lines().dropLast(1).last() shouldBe "Showing first 10 (2 more)"
            report.lines().count { it.startsWith("[") } shouldBe 10
        }

        "maxViolations を変えるとその件数まで出る" {
            val report = definition.validate(tree).report(maxViolations = 3)

            report shouldStartWith "Katachi check failed: 12 violations (Unexpected: 12)\n"
            report.lines().dropLast(1).last() shouldBe "Showing first 3 (9 more)"
            report.lines().count { it.startsWith("[") } shouldBe 3
        }

        "全件表示すると打ち切りの行が出ない" {
            val report = definition.validate(tree).report(maxViolations = Int.MAX_VALUE)

            report.lines().count { it.startsWith("[") } shouldBe 12
            report.lines().last() shouldStartWith "  "
        }
    }

    "種別の並び" - {
        "サマリ行に種別ごとの件数が出て Unexpected のブロックが Missing より先に来る" {
            val report = layoutArchitecture { "gradle" / "libs.versions.toml".file() }
                .validate(repositoryOf { "notes.md"() })
                .report()

            report shouldStartWith "Katachi check failed: 2 violations (Unexpected: 1, Missing: 1)\n"
            report.lines().filter { it.startsWith("[") } shouldBe listOf(
                "[UnexpectedFile] notes.md",
                "[MissingFile] gradle/libs.versions.toml",
            )
        }
    }
})

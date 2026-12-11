package me.tbsten.katachi.test.report

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.check.StaleBaselineEntry
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.report.SarifContext
import me.tbsten.katachi.report.toSarif

/** The `locations[0].physicalLocation` block of the single result in [sarif], as text. */
private fun primaryLocationOf(sarif: String): String =
    sarif.substringAfter("\"locations\": [").substringBefore("          ]")

private fun notificationsOf(sarif: String): String =
    if ("toolExecutionNotifications" in sarif) sarif.substringAfter("\"toolExecutionNotifications\": [").substringBefore("          ]") else ""

private fun Violation.sarifWith(context: SarifContext): String = listOf(this).toSarif(context)

/** The last fallback for SARIF locations, and StaleBaselineEntry. */
class SarifLocationFallbackSpec : FreeSpec({
    "最後にファイル名だけ" - {
        "source roots が無いと宣言元のファイル名だけになり、理由を 1 件書く" {
            val sarif = missing.sarifWith(tree.context(sourceRoots = emptyList()))
            primaryLocationOf(sarif) shouldContain "\"uri\": \"UseCaseRole.kt\""
            primaryLocationOf(sarif) shouldNotContain "region"
            notificationsOf(sarif) shouldContain
                "No source root was given with -Dkatachi.report.sourceRoots and none was found under src/*/kotlin or src/*/java " +
                "of the project root, so declaration sites (FileName.kt:NN) could not be resolved to files. " +
                "Violations declared in the DSL were placed at the file name alone, which GitHub cannot show."
        }

        "同じ理由は 1 回にまとめる" {
            val sarif = listOf(missing, missing, uncheckedCheck).toSarif(tree.context(sourceRoots = emptyList()))
            Regex("No source root was given").findAll(sarif).count() shouldBe 1
        }

        "architecture { } も無ければ、宣言元の無い違反は path をそのまま置く" {
            val sarif = uncheckedCheck.sarifWith(tree.context(sourceRoots = emptyList(), architectureDeclaredAt = null))
            primaryLocationOf(sarif) shouldContain "\"uri\": \".\""
            sarif shouldNotContain "toolExecutionNotifications"
        }

        "architecture { } が解決できないときは、その理由の末尾が「ファイル名だけ」になる" {
            val noArchitectureFile = FakeSarifTree((SARIF_SOURCE_ROOT / "com/example/roles/UseCaseRole.kt").value to "")
            val sarif = uncheckedCheck.sarifWith(noArchitectureFile.context())
            primaryLocationOf(sarif) shouldContain "\"uri\": \"ProjectArchitecture.kt\""
            notificationsOf(sarif) shouldContain
                "Declaration site ProjectArchitecture.kt:12 was not found under any source root (architecture-test/src/test/kotlin). " +
                "The violation was placed at the file name alone, which GitHub cannot show."
        }
    }

    "StaleBaselineEntry" - {
        val stale = StaleBaselineEntry("legacy/Old.kt", "me.tbsten.katachi.check.LayoutCheck", "UnexpectedFile", 2, 0, "katachi-baseline.json")

        "baseline ファイルの該当行に置かれる" {
            val sarif = stale.sarifWith(tree.context())
            primaryLocationOf(sarif) shouldContain "\"uri\": \"android/katachi-baseline.json\""
            primaryLocationOf(sarif) shouldContain "\"startLine\": 5"
        }

        "行が見つからなければ region を省く" {
            val rewritten = FakeSarifTree((SARIF_PROJECT_ROOT / "katachi-baseline.json").value to "{\"version\": 1, \"checks\": {}}\n")
            val sarif = stale.sarifWith(rewritten.context())
            primaryLocationOf(sarif) shouldContain "\"uri\": \"android/katachi-baseline.json\""
            primaryLocationOf(sarif) shouldNotContain "region"
        }

        "baseline ファイルが無ければ architecture { } に落ちる" {
            val gone = FakeSarifTree((SARIF_SOURCE_ROOT / "ProjectArchitecture.kt").value to "")
            val sarif = stale.sarifWith(gone.context())
            primaryLocationOf(sarif) shouldContain "ProjectArchitecture.kt\""
        }
    }
})

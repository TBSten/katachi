package me.tbsten.katachi.test.check.baseline

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.check.KatachiInvalidBaselineFileException
import me.tbsten.katachi.check.KatachiUnsupportedBaselineVersionException
import me.tbsten.katachi.check.UnexpectedDirectory
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.internal.BaselineKey
import me.tbsten.katachi.check.internal.BaselineLedger
import me.tbsten.katachi.check.internal.CheckedViolations
import me.tbsten.katachi.check.internal.parseBaseline
import me.tbsten.katachi.check.internal.renderBaseline
import me.tbsten.katachi.check.internal.updatedWith
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.test.check.architectureOf

private val role: Role = architectureOf { "domain".group { "UseCase".role { } } }.allRoles.single()

private fun layoutRun(vararg violations: Violation): CheckedViolations = CheckedViolations(LAYOUT, violations.toList())

private fun ledgerOf(vararg entries: Pair<BaselineKey, Int>): BaselineLedger = BaselineLedger(mapOf(*entries))

private fun layoutKey(rule: String, path: String): BaselineKey = BaselineKey(check = LAYOUT, rule = rule, path = path)

/** The format of the baseline file, and broken files. */
class BaselineLedgerFileSpec : FreeSpec({
    "ファイルの形式" - {
        val ledger = ledgerOf(
            layoutKey("UnexpectedFile", "app/src/main/kotlin/Util.kt") to 2,
            layoutKey("UnexpectedDirectory", "legacy") to 1,
            BaselineKey(
                check = "me.tbsten.katachi.check.FileConstraintCheck",
                rule = "UnsatisfiedFileConstraint",
                path = "core/domain/useCase/Helper.kt",
                role = "domain.UseCase",
                constraint = "is public",
                declaration = "Helper",
            ) to 1,
        )
        val golden = """
            {
              "version": 1,
              "checks": {
                "me.tbsten.katachi.check.FileConstraintCheck": [
                  {"rule": "UnsatisfiedFileConstraint", "path": "core/domain/useCase/Helper.kt", "role": "domain.UseCase", "constraint": "is public", "declaration": "Helper"}
                ],
                "me.tbsten.katachi.check.LayoutCheck": [
                  {"rule": "UnexpectedFile", "path": "app/src/main/kotlin/Util.kt", "count": 2},
                  {"rule": "UnexpectedDirectory", "path": "legacy"}
                ]
              }
            }
        """.trimIndent() + "\n"

        "決まった並び・1行1項目・末尾に改行1つで書き出す" {
            renderBaseline(ledger) shouldBe golden
        }

        "入力の順番を入れ替えても書き出したバイト列が同じ" {
            val shuffled = BaselineLedger(ledger.entries.entries.reversed().associate { it.key to it.value })
            renderBaseline(shuffled) shouldBe renderBaseline(ledger)
            val updatedForward = BaselineLedger(emptyMap()).updatedWith(
                listOf(layoutRun(UnexpectedDirectory("b"), UnexpectedFile("a.kt", emptyList()), UnexpectedFile("a.kt", emptyList()))),
            )
            val updatedBackward = BaselineLedger(emptyMap()).updatedWith(
                listOf(layoutRun(UnexpectedFile("a.kt", emptyList()), UnexpectedDirectory("b"), UnexpectedFile("a.kt", emptyList()))),
            )
            renderBaseline(updatedForward) shouldBe renderBaseline(updatedBackward)
        }

        "空の台帳は checks を空のオブジェクトで書く" {
            renderBaseline(BaselineLedger(emptyMap())) shouldBe """
                {
                  "version": 1,
                  "checks": {}
                }
            """.trimIndent() + "\n"
        }

        "書き出したものを読むと同じ台帳に戻る" {
            parseBaseline(golden, BASELINE_URI).entries shouldBe ledger.entries
        }

        "引用符・バックスラッシュ・非 ASCII を含むパスも往復する" {
            val odd = ledgerOf(layoutKey("UnexpectedFile", "docs/\"quoted\" \\ 日本語.md") to 1)
            parseBaseline(renderBaseline(odd), BASELINE_URI).entries shouldBe odd.entries
        }
    }

    "壊れたファイル" - {
        fun invalid(text: String): KatachiInvalidBaselineFileException =
            shouldThrow<KatachiInvalidBaselineFileException> { parseBaseline(text, BASELINE_URI) }

        "JSON として読めない" {
            val failure = invalid("{\n  \"version\": 1,\n  \"checks\": {\n")
            failure.problem shouldBe KatachiInvalidBaselineFileException.Problem.NotJson
            failure.message shouldContain BASELINE_URI
            failure.message shouldContain "line"
        }

        "必須のフィールドが無い" {
            val failure = invalid(
                """
                {
                  "version": 1,
                  "checks": {
                    "a.Check": [
                      {"rule": "X"}
                    ]
                  }
                }
                """.trimIndent(),
            )
            failure.problem shouldBe KatachiInvalidBaselineFileException.Problem.MissingField
            failure.message shouldContain "\"path\""
            failure.message shouldContain "line 5"
        }

        "count が 0" {
            invalid(
                """
                {"version": 1, "checks": {"a.Check": [{"rule": "X", "path": "a", "count": 0}]}}
                """.trimIndent(),
            ).problem shouldBe KatachiInvalidBaselineFileException.Problem.CountBelowOne
        }

        "同じキーが2回出る" {
            invalid(
                """
                {"version": 1, "checks": {"a.Check": [{"rule": "X", "path": "a"}, {"rule": "X", "path": "a"}]}}
                """.trimIndent(),
            ).problem shouldBe KatachiInvalidBaselineFileException.Problem.DuplicateEntry
        }

        "版がこの katachi より新しい" {
            val failure = shouldThrow<KatachiUnsupportedBaselineVersionException> {
                parseBaseline("""{"version": 2, "checks": {}}""", BASELINE_URI)
            }
            failure.version shouldBe 2
            failure.message shouldContain "katachi"
        }
    }
})

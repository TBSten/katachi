package me.tbsten.katachi.test.check.baseline

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.internal.BaselineKey
import me.tbsten.katachi.check.internal.BaselineLedger
import me.tbsten.katachi.check.internal.CheckedViolations
import me.tbsten.katachi.check.internal.baselineKeyOf
import me.tbsten.katachi.check.internal.prunedWith
import me.tbsten.katachi.check.internal.reconcile
import me.tbsten.katachi.check.internal.updatedWith
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.test.check.architectureOf

private val role: Role = architectureOf { "domain".group { "UseCase".role { } } }.allRoles.single()

private fun layoutRun(vararg violations: Violation): CheckedViolations = CheckedViolations(LAYOUT, violations.toList())

private fun ledgerOf(vararg entries: Pair<BaselineKey, Int>): BaselineLedger = BaselineLedger(mapOf(*entries))

private fun layoutKey(rule: String, path: String): BaselineKey = BaselineKey(check = LAYOUT, rule = rule, path = path)

class BaselineLedgerSpec : FreeSpec({
    "キー" - {
        "UnsatisfiedFileConstraint は行が変わっても同じキーになる" {
            val before = baselineKeyOf("c.FileConstraintCheck", unsatisfied(line = 3))
            val after = baselineKeyOf("c.FileConstraintCheck", unsatisfied(line = 40))

            after shouldBe before
            before shouldBe BaselineKey(
                check = "c.FileConstraintCheck",
                rule = "UnsatisfiedFileConstraint",
                path = "core/Helper.kt",
                role = "domain.UseCase",
                constraint = "is public",
                declaration = "Helper",
            )
        }

        "行ずれだけなら台帳の項目に一致して棚上げされる" {
            val ledger = ledgerOf(baselineKeyOf("c.X", unsatisfied(line = 3))!! to 1)

            val result = ledger.reconcile(listOf(CheckedViolations("c.X", listOf(unsatisfied(line = 99)))), "katachi-baseline.json")

            result.reported.shouldBeEmpty()
            result.heldBack shouldBe 1
        }

        "Warning はキーを持たず、台帳にも突き合わせにも入らない" {
            val warning = ForeignViolation("app/A.kt", severity = Severity.Warning)

            baselineKeyOf(SCRIPTED, warning).shouldBeNull()
            BaselineLedger(emptyMap()).updatedWith(listOf(CheckedViolations(SCRIPTED, listOf(warning))))
                .entries shouldBe emptyMap()
            val result = BaselineLedger(emptyMap())
                .reconcile(listOf(CheckedViolations(SCRIPTED, listOf(warning))), "katachi-baseline.json")
            result.reported shouldContainExactly listOf(warning)
            result.heldBack shouldBe 0
        }

        "第三者の check の違反は check + label + パスで突き合わせる" {
            val key = baselineKeyOf(SCRIPTED, ForeignViolation("app/A.kt", label = "TodoRule"))
            key shouldBe BaselineKey(check = SCRIPTED, rule = "TodoRule", path = "app/A.kt")

            val ledger = ledgerOf(key!! to 1)
            ledger.reconcile(
                listOf(CheckedViolations(SCRIPTED, listOf(ForeignViolation("app/A.kt", label = "TodoRule")))),
                "katachi-baseline.json",
            ).reported.shouldBeEmpty()
            // Same path, another label: a different rule, so a new violation.
            ledger.reconcile(
                listOf(CheckedViolations(SCRIPTED, listOf(ForeignViolation("app/A.kt", label = "FixmeRule")))),
                "katachi-baseline.json",
            ).reported.map { it.label } shouldBe listOf("FixmeRule", "StaleBaselineEntry")
            // Same label and path, filed under another check: also not the entry.
            ledger.reconcile(
                listOf(
                    CheckedViolations(SCRIPTED, emptyList()),
                    CheckedViolations(OTHER_SCRIPTED, listOf(ForeignViolation("app/A.kt", label = "TodoRule"))),
                ),
                "katachi-baseline.json",
            ).reported.map { it.label } shouldBe listOf("TodoRule", "StaleBaselineEntry")
        }
    }

    "件数" - {
        val key = layoutKey("UnexpectedFile", "app/Util.kt")
        val ledger = ledgerOf(key to 2)
        fun found(count: Int) = layoutRun(*Array(count) { UnexpectedFile("app/Util.kt", emptyList()) })

        "台帳が2件で今が2件なら全部棚上げされる" {
            val result = ledger.reconcile(listOf(found(2)), "katachi-baseline.json")
            result.reported.shouldBeEmpty()
            result.heldBack shouldBe 2
        }

        "今が3件なら3件とも報告し、超過として数える" {
            val result = ledger.reconcile(listOf(found(3)), "katachi-baseline.json")
            result.reported.map { it.label } shouldBe List(3) { "UnexpectedFile" }
            result.exceeded shouldBe 3
            result.heldBack shouldBe 0
        }

        "今が1件なら1件は棚上げし、stale として allowed 2 / found 1 を出す" {
            val result = ledger.reconcile(listOf(found(1)), "katachi-baseline.json")
            result.heldBack shouldBe 1
            val stale = result.stale.single()
            stale.allowed shouldBe 2
            stale.found shouldBe 1
            stale.path shouldBe "app/Util.kt"
            stale.rule shouldBe "UnexpectedFile"
            stale.check shouldBe LAYOUT
            stale.baselinePath shouldBe "katachi-baseline.json"
        }

        "走らなかった check の項目は stale にも一致にもならない" {
            val result = ledgerOf(BaselineKey(SCRIPTED, "TodoRule", "a.kt") to 1)
                .reconcile(listOf(layoutRun()), "katachi-baseline.json")
            result.stale.shouldBeEmpty()
            result.heldBack shouldBe 0
        }
    }

    "update と prune" - {
        "update は走った check の項目だけを今の違反で置き換える" {
            val ledger = ledgerOf(
                layoutKey("UnexpectedFile", "old.kt") to 1,
                BaselineKey(SCRIPTED, "TodoRule", "a.kt") to 1,
            )
            val updated = ledger.updatedWith(listOf(layoutRun(UnexpectedFile("new.kt", emptyList()), UnexpectedFile("new.kt", emptyList()))))

            updated.entries shouldBe mapOf(
                layoutKey("UnexpectedFile", "new.kt") to 2,
                BaselineKey(SCRIPTED, "TodoRule", "a.kt") to 1,
            )
        }

        "prune は件数を今の件数まで下げ、0 になった項目を消し、新しい違反は足さない" {
            val ledger = ledgerOf(
                layoutKey("UnexpectedFile", "a.kt") to 3,
                layoutKey("UnexpectedFile", "gone.kt") to 1,
            )
            val pruned = ledger.prunedWith(
                listOf(layoutRun(UnexpectedFile("a.kt", emptyList()), UnexpectedFile("brand-new.kt", emptyList()))),
            )

            pruned.entries shouldBe mapOf(layoutKey("UnexpectedFile", "a.kt") to 1)
        }
    }
})

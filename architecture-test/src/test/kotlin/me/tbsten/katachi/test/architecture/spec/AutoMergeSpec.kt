package me.tbsten.katachi.test.architecture.spec

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.test.architecture.architectureutil.DefaultAutoMergeComponents
import me.tbsten.katachi.test.architecture.architectureutil.DiffSummary
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.impactComponentsOf
import me.tbsten.katachi.test.architecture.architectureutil.judgeReview
import me.tbsten.katachi.test.architecture.architectureutil.parseAllowedComponents
import me.tbsten.katachi.test.architecture.architectureutil.readDiffSummary
import me.tbsten.katachi.test.architecture.architectureutil.shouldReview
import me.tbsten.katachi.test.architecture.architectureutil.verdictJson
import me.tbsten.katachi.test.architecture.projectArchitecture

/** A role found by what it touches, so that renaming a role does not break these. */
private fun rolesWhere(predicate: (Set<ScopeOfImpactComponent>) -> Boolean): List<String> =
    projectArchitecture.allRoles
        .filter { predicate(projectArchitecture.impactComponentsOf(it)) }
        .map { it.qualifiedName }

private val allowedOnly = rolesWhere { it.isNotEmpty() && DefaultAutoMergeComponents.containsAll(it) }
private val coreDsl = rolesWhere { ScopeOfImpactComponent.CoreDsl in it }

class AutoMergeSpec : FreeSpec({
    fun judge(summary: DiffSummary, allowed: Set<ScopeOfImpactComponent> = DefaultAutoMergeComponents) =
        judgeReview(summary, projectArchitecture, allowed)

    "前提: 許可した部品だけを触る Role と、core/DSL を触る Role がどちらも定義にある" {
        (allowedOnly.isNotEmpty()) shouldBe true
        (coreDsl.isNotEmpty()) shouldBe true
    }

    "許可した部品だけを触る Role だけが変わったなら、レビューは要らない" {
        val verdict = judge(DiffSummary(changedRoles = allowedOnly.take(2)))
        verdict.shouldReview shouldBe false
        verdict.reasons shouldBe emptyList()
    }

    "許可していない部品（core/DSL）を触る Role が 1 つでも混ざるとレビューが要る" {
        val verdict = judge(DiffSummary(changedRoles = allowedOnly.take(1) + coreDsl.first()))
        verdict.shouldReview shouldBe true
        verdict.reasons.single() shouldContain coreDsl.first()
        verdict.reasons.single() shouldContain "CoreDsl"
        verdict.impactComponents shouldContain ScopeOfImpactComponent.CoreDsl
    }

    "allow を、その Role が触る部品まで広げると通る" {
        val role = projectArchitecture.allRoles.first { it.qualifiedName == coreDsl.first() }
        val summary = DiffSummary(changedRoles = listOf(role.qualifiedName))
        shouldReview(summary, projectArchitecture) shouldBe true
        shouldReview(summary, projectArchitecture, projectArchitecture.impactComponentsOf(role)) shouldBe false
    }

    "どの Role にも入らないファイル・ignore されたファイルが 1 件でもあればレビューが要る" {
        val roles = allowedOnly.take(1)
        judge(DiffSummary(roles, noRoleFileCount = 1)).shouldReview shouldBe true
        judge(DiffSummary(roles, noRoleDeletedFileCount = 1)).shouldReview shouldBe true
        judge(DiffSummary(roles, ignoredFileCount = 1)).shouldReview shouldBe true
    }

    "変わった Role が無い、または定義に無い Role ならレビューが要る" {
        judge(DiffSummary(changedRoles = emptyList())).shouldReview shouldBe true
        val unknown = judge(DiffSummary(changedRoles = listOf("No.Such.Role")))
        unknown.shouldReview shouldBe true
        unknown.reasons.single() shouldContain "No.Such.Role"
    }

    "理由は全部出る（1 つ見つけて止めない）" {
        val verdict = judge(DiffSummary(listOf(coreDsl.first(), "No.Such.Role"), noRoleFileCount = 2, ignoredFileCount = 1))
        verdict.reasons.size shouldBe 4
    }

    "diff report の JSON の summary を読める。無い件数は 0" {
        val summary = readDiffSummary(
            """{"summary":{"changedRoles":["A.B","C"],"noRoleFileCount":2,"ignoredFileCount":1},"nodes":[]}""",
        )
        summary shouldBe DiffSummary(listOf("A.B", "C"), noRoleFileCount = 2, noRoleDeletedFileCount = 0, ignoredFileCount = 1)
    }

    "allow は enum の名前をカンマで並べる。知らない名前は何が書けるかを添えて落ちる" {
        parseAllowedComponents("Docs, Sample") shouldBe setOf(ScopeOfImpactComponent.Docs, ScopeOfImpactComponent.Sample)
        val failure = runCatching { parseAllowedComponents("Docs,Nope") }.exceptionOrNull()
        failure!!.message!! shouldContain "Nope"
        failure.message!! shouldContain "CoreDsl"
    }

    "判定は JSON に書き出せる" {
        val json = verdictJson(judge(DiffSummary(coreDsl.take(1))))
        json shouldContain "\"shouldReview\": true"
        json shouldContain "\"CoreDsl\""
    }
})

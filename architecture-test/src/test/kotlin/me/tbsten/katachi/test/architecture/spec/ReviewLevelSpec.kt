package me.tbsten.katachi.test.architecture.spec

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.impactComponentsOf
import me.tbsten.katachi.test.architecture.architectureutil.withClue
import me.tbsten.katachi.test.architecture.processor.reviewlevel.ReviewLevel
import me.tbsten.katachi.test.architecture.processor.reviewlevel.reviewLevelOf
import me.tbsten.katachi.test.architecture.projectArchitecture

private val reviewSkippableComponents = setOf(ScopeOfImpactComponent.Docs, ScopeOfImpactComponent.CiAndDevSupport)

private fun Role.reviewLevel(): ReviewLevel = reviewLevelOf(this, projectArchitecture.allGroups)

class ReviewLevelSpec : FreeSpec({
    "reviewLevel が Skip の Role は、docs と CI・開発にしか影響しない（それ以外の変更が レビュー:不要 にならない）" {
        assertSoftly {
            projectArchitecture.allRoles.filter { it.reviewLevel() == ReviewLevel.Skip }.forEach { role ->
                {
                    (projectArchitecture.impactComponentsOf(role) - reviewSkippableComponents).shouldBeEmpty()
                }.withClue("${role.qualifiedName} は reviewLevel が Skip だが、docs・CI・開発の外に影響する")
            }
        }
    }

    "reviewLevel が Skip の Role が 1 つはある（判定がいつも Required にならない）" {
        projectArchitecture.allRoles.filter { it.reviewLevel() == ReviewLevel.Skip }.shouldNotBeEmpty()
    }

    "テストだけの Role と katachi の開発用の AI 向けルールは Skip、検査の定義とベンチマークは Required のまま" {
        val levels = projectArchitecture.allRoles.associate { it.qualifiedName to it.reviewLevel() }
        listOf(
            "DevSupport.AiAgent.AgentRule",
            "DevSupport.AiAgent.AgentSkill",
            "Library.Testing.DocsTest",
            "Library.Testing.UnitTest.Spec",
            "Library.Testing.UnitTest.TestingSupport",
        ).forEach { levels[it] shouldBe ReviewLevel.Skip }
        listOf(
            "Library.Testing.Benchmarks",
            "Library.Testing.ArchitectureTest.ArchitectureTest.CustomProcessors",
        ).forEach { levels[it] shouldBe ReviewLevel.Required }
    }
})

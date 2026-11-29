package me.tbsten.katachi.test.architecture.spec

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import me.tbsten.katachi.automerge.AutoMerge
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.impactComponentsOf
import me.tbsten.katachi.test.architecture.architectureutil.withClue
import me.tbsten.katachi.test.architecture.projectArchitecture

private val autoMergeableComponents = setOf(ScopeOfImpactComponent.Docs, ScopeOfImpactComponent.CiAndDevSupport)

// The same order katachiAutoMerge reads it in: the role's own value, else the nearest group's.
private fun Role.isAutoMergeable(): Boolean = this[AutoMerge]
    ?: projectArchitecture.allGroups
        .filter { groupPath.take(it.path.size) == it.path }
        .sortedByDescending { it.path.size }
        .firstNotNullOfOrNull { it[AutoMerge] }
    ?: false

class AutoMergeSpec : FreeSpec({
    "autoMerge の Role は、docs と CI・開発にしか影響しない（それ以外の変更が bot の承認で通らない）" {
        assertSoftly {
            projectArchitecture.allRoles.filter { it.isAutoMergeable() }.forEach { role ->
                {
                    (projectArchitecture.impactComponentsOf(role) - autoMergeableComponents).shouldBeEmpty()
                }.withClue("${role.qualifiedName} は autoMerge だが、docs・CI・開発の外に影響する")
            }
        }
    }

    "autoMerge の Role が 1 つはある（判定がいつも「要レビュー」にならない）" {
        projectArchitecture.allRoles.filter { it.isAutoMergeable() }.shouldNotBeEmpty()
    }
})

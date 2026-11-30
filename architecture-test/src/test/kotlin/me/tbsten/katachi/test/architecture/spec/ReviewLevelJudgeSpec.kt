package me.tbsten.katachi.test.architecture.spec

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.test.architecture.processor.reviewlevel.ReviewLevel
import me.tbsten.katachi.test.architecture.processor.reviewlevel.judge
import me.tbsten.katachi.test.architecture.processor.reviewlevel.reviewLevel

private val sample = architecture {
    "Docs".group {
        reviewLevel = ReviewLevel.Skip
        "Guide".role { layout { "docs".ignore() } }
        "Release".role {
            reviewLevel = ReviewLevel.Required
            layout { "CHANGELOG.md".file() }
        }
    }
    "Core".role { layout { "src" / "*.kt".file() } }
}

private fun role(name: String) = sample.allRoles.single { it.qualifiedName == name }

private fun judgeOf(
    changed: List<String> = emptyList(),
    ignoring: List<String> = emptyList(),
    noRole: Int = 0,
    noRoleDeleted: Int = 0,
    unownedIgnored: Int = 0,
) = judge(changed.map(::role), ignoring.map(::role), noRole, noRoleDeleted, unownedIgnored, sample.allGroups)

class ReviewLevelJudgeSpec : FreeSpec({
    "変わった Role がすべて Skip なら Skip（group の値を継ぐ）" {
        val verdict = judgeOf(ignoring = listOf("Docs.Guide"))
        verdict.level shouldBe ReviewLevel.Skip
        verdict.reasons shouldBe emptyList()
    }

    "Role 自身の Required は group の Skip より強い" {
        judgeOf(changed = listOf("Docs.Release")).level shouldBe ReviewLevel.Required
    }

    "何も書いていない Role は Required" {
        judgeOf(changed = listOf("Core")).reasons shouldContainExactly listOf("Core is at review level Required.")
    }

    "Role に入らないファイル・どの Role も ignore していない場所のファイル・Role が無い変更は Required で、理由をすべて並べる" {
        judgeOf(noRole = 1, noRoleDeleted = 2, unownedIgnored = 3).reasons shouldContainExactly listOf(
            "1 changed file(s) belong to no role.",
            "2 deleted file(s) belonged to no role.",
            "3 changed file(s) are under an ignored directory no role owns.",
            "No role changed.",
        )
    }
})

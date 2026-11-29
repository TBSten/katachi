package me.tbsten.katachi.test.architecture

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.assertNoErrors
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.impactComponentsOf
import me.tbsten.katachi.test.architecture.architectureutil.withClue

class ProjectArchitectureSpec : FreeSpec({
    "リポジトリ全体が projectArchitecture の宣言どおりで、警告も1件も出ない" {
        // `assertNoErrors` fails on a `Severity.Error` exactly as `assert()` does, and hands back
        // the rest of the run -- the warnings. A warning alone is printed to stderr and the test
        // still passes, and a passing test's stderr never reaches the Gradle console, so a
        // `[MissingDescription]` or `[AmbiguousLayout]` introduced by an edit to a `layout { }`
        // would go unnoticed without the `shouldBe`. One call is one walk: `assert()` followed by
        // `validate()` walked the repository and ran every konsist constraint twice.
        projectArchitecture.assertNoErrors(FileConstraintCheck()) shouldBe emptyList()
    }

    "全ての Role に、影響するコンポーネントが（親 Group の分も含めて）1 つ以上書かれている" {
        assertSoftly {
            projectArchitecture.allRoles.forEach { role ->
                {
                    projectArchitecture.impactComponentsOf(role) shouldNotBe emptySet<ScopeOfImpactComponent>()
                }.withClue("${role.qualifiedName} に scopeOfImpactComponents が無い")
            }
        }
    }
})

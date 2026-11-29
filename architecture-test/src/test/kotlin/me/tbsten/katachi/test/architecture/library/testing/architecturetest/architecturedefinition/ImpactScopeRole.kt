package me.tbsten.katachi.test.architecture.library.testing.architecturetest.architecturedefinition

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.testSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.ARCHITECTURE_TEST_PACKAGE
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.impactScope() = "ImpactScope".role {
    title = "影響範囲の部品"
    summary = "role・group に「どのコンポーネントに影響するか」を書くための metadata・コンポーネントの enum と、それを読む自動マージ判定"
    example("architectureutil/Scope.kt", "scopeOfImpactComponents と、CONTRIBUTING のコンポーネント一覧に対応する enum")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        "architecture-test" / testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "architectureutil" {
            // None holds a wildcard, so all of them are required: a new shared file is a decision
            // written here, and moving one under a group's package is reported.
            "AutoMerge".ktFile()
            "AutoMergeJudge".ktFile()
            "ListExt".ktFile()
            "Scope".ktFile()
            "WithClue".ktFile()
        }
    }
    impactScopeSupport()
}

private fun RoleScope.impactScopeSupport() =
    "影響範囲の部品は metadata の宣言だけを持つ".ktFileContent {
        `package`(matchingDirectory)

        `import`("io.kotest.assertions.withClue")
        `import`("java.io.File")
        `import`("kotlinx.serialization.json.*")
        `import`("me.tbsten.katachi.diff.*")
        `import`("me.tbsten.katachi.processor.*")
        `import`("me.tbsten.katachi.dsl.*")

        allow(anythingElse)
    }

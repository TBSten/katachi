package me.tbsten.katachi.test.architecture.library.testing.architecturetest.architecturetest

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.testSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.ARCHITECTURE_TEST_PACKAGE
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.customProcessors() = "CustomProcessors".role {
    title = "このリポジトリ専用の processor"
    summary = "katachi 自身の定義の上で動かす、このリポジトリの CI・開発のためだけの processor。katachi としては配らない"
    description = """
        built-in processor にはせず、このリポジトリの中だけで使う processor とその metadata を置きます。
        1 つの processor につき `processor/` の下に 1 つのパッケージを作り、`ProjectArchitectureEntryPoint` に登録して
        `architecture-test/build.gradle.kts` の `registerKatachiProcessorTask` でタスクにします。

        今あるのは `reviewlevel/`（PR に レビュー:不要 / レビュー:必要 のラベルを付けるための判定、KATACHI-518）だけです。
    """.trimIndent()
    example("processor/reviewlevel/ReviewLevel.kt", "reviewLevel の metadata と、role の段階の決め方")
    example("processor/reviewlevel/ReviewLevelJudge.kt", "katachiDiff の JSON からレビュー要否を判定する processor")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        "architecture-test" / testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "processor" / "*" / "*".ktFile()
    }
}

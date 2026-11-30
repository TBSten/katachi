package me.tbsten.katachi.test.architecture.library.core.api.processor

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.KATACHI_MAIN_PACKAGE
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents
import me.tbsten.katachi.test.architecture.konsist.LayerDependency

fun DeclarationContainerScope.core() = "Core".role {
    title = "processor の土台"
    summary = "アーキテクチャ定義を読み、結果を `Result` で返す processor の入口"
    description = """
        利用者が自分の processor を書くための土台です。定義を `ArchitectureProcessContext` として受け取り、結果を `Result` で返す `ArchitectureProcessor` と、その引数・コマンドラインまわりを `processor` パッケージ直下に置きます。
        検査・ドキュメント生成・テンプレート生成も、この土台の上に載った processor です。
    """.trimIndent()

    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CoreProcessorApi)
    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "processor" / "*".ktFile()
        }
    }

    coreFileContent()
}

private fun RoleScope.coreFileContent() = ktFileContent {
    `package`(matchingDirectory)

    LayerDependency.import()

    allow(anythingElse)
}

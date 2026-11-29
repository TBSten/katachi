package me.tbsten.katachi.test.architecture.library.core.api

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

fun DeclarationContainerScope.marker() = "Marker".role {
    title = "opt-in のマーカー"
    summary = "利用者に使い方を約束する `@ExperimentalKatachiApi` と、katachi の内側の連携だけに開く `@InternalKatachiApi`"
    description = """
        katachi の API に付ける opt-in の印です。`@ExperimentalKatachiApi` は「使ってよいが、形はまだ変わる」、`@InternalKatachiApi` は「katachi の別モジュールのために公開しているだけで、触らないこと」を表します。
        名前が `*KatachiApi` で終わる public な annotation class だけを、`me.tbsten.katachi` 直下に置きます。
    """.trimIndent()

    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CoreDsl, ScopeOfImpactComponent.CoreProcessorApi)
    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "*KatachiApi".ktFile()
        }
    }

    markerFileContent()
}

private fun RoleScope.markerFileContent() = ktFileContent {
    `package`(matchingDirectory)

    required(public, annotation, `class`, "*KatachiApi")
}

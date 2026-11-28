package me.tbsten.katachi.test.architecture.library.core.api.processor.buildinprocessors

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.KATACHI_MAIN_PACKAGE
import me.tbsten.katachi.test.architecture.laterLayerImportsOf

@OptIn(ExperimentalKatachiApi::class)
fun DeclarationContainerScope.buildInProcessors() = "BuildInProcessors".role {
    title = "組み込みの processor"
    summary = "katachi が最初から持っている processor。検査・ドキュメント・テンプレート・差分レポート・SARIF 出力"
    description = """
        katachi が最初から持っている processor です。1つの定義から、検査（check）・ドキュメント（docs）・テンプレート（template）・差分レポート（diff）・レポート出力（report）を行います。
    """.trimIndent()

    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "check" / "*".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "check" / "**" / "*".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "docs" / "*".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "docs" / "**" / "*".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "template" / "*".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "template" / "**" / "*".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "diff" / "*".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "diff" / "internal" / "*".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "report" / "*".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "report" / "internal" / "*".ktFile()
            // The version `tool.driver.semanticVersion` reports. Written as `version=${katachiVersion}`
            // and expanded by `processResources`, so the running katachi can read its own version
            // from a class directory as well as from a jar.
            mainSourceSet / "resources" / "META-INF" / "katachi" / "version.properties".file()
        }
    }

    buildInProcessorsFileContent()
}

// What a declaration may be is left to `PublicDeclarationSpec`, which reads the KDoc and the `.internal` line.
// The ban covers what comes after `template`, the latest of the five layers; the order among the five is
// not checked here because one role holds all of them.
@OptIn(ExperimentalKatachiApi::class)
private fun RoleScope.buildInProcessorsFileContent() = ktFileContent {
    `package`(matchingDirectory)
    `import`("**")
    laterLayerImportsOf("template").forEach { not.`import`(it) }
    allow(anythingElse)
}

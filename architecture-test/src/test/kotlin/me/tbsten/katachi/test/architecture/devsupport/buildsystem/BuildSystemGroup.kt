package me.tbsten.katachi.test.architecture.devsupport.buildsystem

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.buildSystemGroup() = "BuildSystem".group {
    title = "ビルドシステム"
    description = """
        `gradle { }` が Gradle の設定ファイル一式（SettingsScript・BuildScript・GradleProperties・VersionCatalog・DaemonJvmProperties・GradleWrapper）を宣言し、
        buildSrc だけをここの BuildLogic が足します。
    """.trimIndent()

    val ci = listOf(ScopeOfImpactComponent.CiAndDevSupport)
    gradle {
        launcherScript { scopeOfImpactComponents += ci }
        wrapperJar { scopeOfImpactComponents += ci }
        wrapperProperties { scopeOfImpactComponents += ci }
        settingsScript { scopeOfImpactComponents += ci }
        buildScript { scopeOfImpactComponents += ci }
        gradleProperties { scopeOfImpactComponents += ci }
        versionCatalog { scopeOfImpactComponents += ci }
        daemonJvmProperties { scopeOfImpactComponents += ci }
        buildLogic()
    }
}

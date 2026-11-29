package me.tbsten.katachi.test.architecture.devsupport.ideconfiguration

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.runConfiguration() = "RunConfiguration".role {
    title = "IDE の実行構成"
    summary = "IntelliJ IDEA で共有する実行構成"
    example("generateApiDocs.run.xml", "API リファレンスを作り直す Gradle タスクを IDE から走らせる")
    layout {
        ".run" / "*.run.xml".file()
    }
}

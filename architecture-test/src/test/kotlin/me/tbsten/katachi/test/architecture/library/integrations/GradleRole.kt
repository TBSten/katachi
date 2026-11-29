package me.tbsten.katachi.test.architecture.library.integrations

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.gradle.testSourceSet
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.gradlePluginModule() = "Gradle".role {
    title = "プラグイン本体"
    summary = "processor ごとのタスク（katachiDocs など）を登録する plugin。利用者の Gradle デーモンに読まれるので Java で書く"
    description = """
        このモジュールのソースは全部 `.java` です。Konsist 0.17.3 は `.kt` しか読めないので `konsist { }` は置けません
        （置くと `KatachiKonsistNoKotlinFilesException` になります）。同じ理由で Gradle group にも `konsist { }` はありません。
    """.trimIndent()
    example("KatachiPlugin.java", "plugin 本体。登録キーごとに katachi<Key> タスクを登録する")
    example("KatachiProcessorTask.java", "processor を1つ決め打ちにし、test の runtimeClasspath で JVM を起動するタスク")
    example("KatachiExtension.java", "利用者が書く katachi { } ブロック")
    example("GenerateKatachiEntryPointTask.java", "architecture の参照とレジストリだけを吐くコード生成")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.GradlePlugin)
    layout {
        "katachi-gradle-plugin" {
            mainSourceSet / "java" / "me/tbsten/katachi/gradle" / "*.java".file()
            testSourceSet / "java" / "me/tbsten/katachi/test/gradle" / "*.java".file()
        }
    }
}

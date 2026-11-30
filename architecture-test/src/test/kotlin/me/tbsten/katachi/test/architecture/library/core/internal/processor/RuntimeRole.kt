package me.tbsten.katachi.test.architecture.library.core.internal.processor

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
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

fun DeclarationContainerScope.runtime() = "Runtime".role {
    title = "プロセッサの実行"
    summary = "processor を CLI やエントリーポイント越しに走らせる内部の実装"
    example("StringMapDecoder.kt", "--arg key=value を processor の Args 型に読み替える")
    example("KatachiEntryPoint.kt", "Gradle plugin が生成する object が実装する唯一の型。main() が名前で読むのはここだけ")
    example("ProcessorRun.kt", "CLI から複数の processor を型消去された経路で走らせる")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CoreProcessorApi)
    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "processor" / "internal" / "*".ktFile()
        }
    }
    packageAndLayerImports()
}

private fun RoleScope.packageAndLayerImports() =
    ktFileContent {
        `package`(matchingDirectory)
        LayerDependency.import()
        // What a declaration may be is left to `PublicDeclarationSpec`, which reads the KDoc and the `.internal` line.
        allow(anythingElse)
    }


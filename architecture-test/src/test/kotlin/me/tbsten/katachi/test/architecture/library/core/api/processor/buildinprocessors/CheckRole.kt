package me.tbsten.katachi.test.architecture.library.core.api.processor.buildinprocessors

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.laterLayerImportsOf
import me.tbsten.katachi.test.architecture.KATACHI_MAIN_PACKAGE

fun DeclarationContainerScope.check() = "Check".role {
    title = "検査"
    summary = "利用者が呼ぶ assert() と、宣言に導かれた1度だけの走査、その結果と報告の組み立て"
    example("Assert.kt", "利用者がテストに書く1行")
    example("Scan.kt", "唯一の走査")
    example("Violation.kt", "報告される1件")
    example("ViolationReport.kt", "違反1件を人が読める1ブロックにする")
    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "check" / "*".ktFile()
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "check" / "**" / "*".ktFile()
        }
    }
    packageAndLayerImports()
}

private const val LAYER: String = "check"

// Written here rather than in a shared file: katachi captures the first frame outside itself as
// the declaration site of a `konsist { }`, of a `ktFileContent { }` and of each line in it, so a
// shared wrapper would make every layer role report the same line.
@OptIn(ExperimentalKatachiApi::class)
private fun RoleScope.packageAndLayerImports() =
    ktFileContent {
        `package`(matchingDirectory)
        `import`("**")
        laterLayerImportsOf(LAYER).forEach { not.`import`(it) }
        // What a declaration may be is left to `PublicDeclarationSpec`, which reads the KDoc and the `.internal` line.
        allow(anythingElse)
    }


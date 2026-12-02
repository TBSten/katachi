package me.tbsten.katachi.test.architecture.library.testing.unittest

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

fun DeclarationContainerScope.spec() = "Spec".role {
    title = "スペック"
    summary = "kotest の FreeSpec。振る舞いを1つ確かめる"
    example("ScanSpec.kt", "走査そのものを確かめる")
    example("DeclarationSiteSpec.kt", "定義の宣言の場所と名前が約束どおりであることを確かめる")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        // `**` stands for the package levels below the source set. They mirror the
        // production packages and are not worth writing twice, so the `*_TEST_PACKAGE`
        // constants are deliberately not used here — unlike in `SpecSupport`, which names single
        // files and therefore has to say where they are.
        "katachi" {
            description = "ライブラリ本体の振る舞い。偽のファイルシステムで完結し、Konsist も Gradle も要らないもの"
            testSourceSet / kotlin / "**" / "*Spec".ktFile()
        }
        "katachi-konsist" {
            description = "Konsist 連携の振る舞い。実ファイルを書き出して Konsist に読ませる必要があるもの"
            testSourceSet / kotlin / "**" / "*Spec".ktFile()
        }
        "katachi-konture" {
            description = "Konture 連携の振る舞い。実ファイルを書き出して Konture に読ませる必要があるもの"
            testSourceSet / kotlin / "**" / "*Spec".ktFile()
        }
        "katachi-script" {
            description = "katachi コマンドの振る舞い。一時ディレクトリに作業用ディレクトリを作って確かめるもの"
            testSourceSet / kotlin / "**" / "*Spec".ktFile()
        }
        "architecture-test" {
            description = "katachi を利用者として使う側。このリポジトリ自身の定義について確かめるもの（定義の検査そのものの ProjectArchitectureSpec は除く）"
            testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "spec" / "ReviewLevelSpec".ktFile()
            testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "spec" / "ReviewLevelJudgeSpec".ktFile()
            testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "spec" / "DeclarationSiteSpec".ktFile()
            testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "spec" / "DocumentationGenerationSpec".ktFile()
            testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "spec" / "ImplSpec".ktFile()
            testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "spec" / "InternalDeclarationSpec".ktFile()
            testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "spec" / "LayerDependencySpec".ktFile()
            testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "spec" / "LayerImportSnapshotSpec".ktFile()
            testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "spec" / "PublicDeclarationSpec".ktFile()
            testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "spec" / "RoleCoverageSpec".ktFile()
            testSourceSet / kotlin / ARCHITECTURE_TEST_PACKAGE / "spec" / "ScopeSpec".ktFile()
        }
        "tool/dokka" {
            description = "API リファレンス用の Dokka プラグインの振る舞い。インラインのソースから Dokka を実際に走らせて確かめるもの"
            testSourceSet / kotlin / "**" / "*Spec".ktFile()
        }
    }
    specIsOneFreeSpec()
}

// What a spec shares with another file of its module is `internal`; a public declaration
// next to a spec would be a second kind of file hiding under the `*Spec.kt` name.
private fun RoleScope.specIsOneFreeSpec() =
    "スペックのファイルはファイル名と同じ FreeSpec の class 1つと、private / internal な部品だけを持つ".ktFileContent {
        `package`(matchingDirectory)

        `import`("**")
        // A spec opting in to an internal or experimental API, exercising a deprecated one or reading a backend's internals says so once at its top.
        fileAnnotation("OptIn")
        fileAnnotation("Suppress(*DEPRECATION*)")
        fileAnnotation("Suppress(*INVISIBLE_*)")

        required(`class`, fileName).superclass("FreeSpec")
        allow(private, anythingElse)
        allow(internal, anythingElse)
    }

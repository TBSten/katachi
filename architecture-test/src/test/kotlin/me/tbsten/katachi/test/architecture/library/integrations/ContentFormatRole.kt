package me.tbsten.katachi.test.architecture.library.integrations

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents
import me.tbsten.katachi.test.architecture.contentFormats

fun DeclarationContainerScope.contentFormatModules() = "ContentFormat".role {
    title = "ファイルの中身の検査の入口 (katachi-<形式>)"
    summary = "<形式>FileContent { } と <形式>FileSchema(...) を layout { } の中に書けるようにする。形式ごとに 1 モジュール"
    description = """
        利用者が書く語彙だけを置く場所です。形式が共通で使う語彙と検査は `:katachi` の `filecontent` パッケージに、その形式のパーサは `internal` パッケージ（ContentFormatInternal）にあります。
        形式を足すときは `PackagePaths.kt` の `contentFormats()` に名前を足します。
        パーサのライブラリの型は、ここには出しません。import できるのは katachi と、JSON Schema を値で受け取るための `JsonElement` だけです。
    """.trimIndent()
    example("JsonFileContent.kt", "jsonFileContent { } の 2 つの入口（role と layout の中の 1 ファイル）")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.Json, ScopeOfImpactComponent.Yaml, ScopeOfImpactComponent.Xml, ScopeOfImpactComponent.Markdown)
    layout {
        contentFormats().forEach { format ->
            "katachi-$format" {
                mainSourceSet / kotlin / "me/tbsten/katachi/$format" / "*{FileContent,FileSchema,Scope,ScopeImpl,Exceptions}".ktFile()
            }
        }
    }
    entriesOfOneFormatOnly()
}

private fun RoleScope.entriesOfOneFormatOnly() =
    "入口の関数・その語彙の interface・例外だけを公開し、パーサの型を出さない".ktFileContent {
        `package`(matchingDirectory)

        `import`("me.tbsten.katachi.**")
        // The one type of another library in the public face: a JSON Schema written as a value.
        `import`("kotlinx.serialization.json.JsonElement")
        // An entry hands its block to the shared layer, whose internals ask for the opt-in.
        fileAnnotation("OptIn(*InternalKatachiApi*)")

        // The context is what keeps an entry inside `layout { }` and a role.
        allow(`fun`, "*File{Content,Schema}").context("*: FileConstraintScope")
        allow(`fun`, "String", "*File{Content,Schema}").context("*: FileConstraintScope")

        // A format with a vocabulary of its own declares it as sealed interfaces. What implements one is an internal
        // class beside it, the one place Kotlin lets a sealed interface be implemented.
        allow(sealed, `interface`, "*Scope") { allow(`fun`, "*") }
        allow(internal, `class`, "*ScopeImpl") { allow(anythingElse) }

        allow(`class`, "Katachi*Exception").superclass("KatachiDeclarationException") { allow(`val`, "*") }

        allow(private, anythingElse)
    }

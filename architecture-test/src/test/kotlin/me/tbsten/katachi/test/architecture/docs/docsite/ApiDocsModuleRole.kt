package me.tbsten.katachi.test.architecture.docs.docsite

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents
import me.tbsten.katachi.test.architecture.contentFormats

fun DeclarationContainerScope.apiDocsModule() = "ApiDocsModule".role {
    title = "API リファレンスのモジュール説明"
    summary = "Dokka の includes に渡す Module.md。モジュール自身と、公開パッケージそれぞれの概要を持つ"
    description = """
        `Module.md` は、Dokka の `includes` に渡すパッケージ概要の唯一の置き場です。Kotlin にはパッケージ自身の KDoc を書く場所がありません。
        `Module.md` を持つ 8 モジュール（katachi・katachi-konsist・katachi-konture・katachi-json・katachi-yaml・katachi-xml・katachi-markdown・katachi-script）を 1 本ずつ宣言しているので、どれかの `Module.md` が消えると `MissingFile` になります。`Module.md` を足したモジュールは、ここにも足します。
    """.trimIndent()
    example("katachi/Module.md", "# Module katachi の段落と、公開パッケージごとの # Package 見出し")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.Docs)
    layout {
        "katachi" {
            description = "katachi 自身のモジュールと、その公開パッケージそれぞれの説明"
            "Module.md".file()
        }
        "katachi-konsist" {
            description = "katachi-konsist モジュールと、その公開パッケージそれぞれの説明"
            "Module.md".file()
        }
        "katachi-konture" {
            description = "katachi-konture モジュールと、その公開パッケージそれぞれの説明"
            "Module.md".file()
        }
        contentFormats().forEach { format ->
            "katachi-$format" {
                description = "katachi-$format モジュールと、その公開パッケージの説明"
                "Module.md".file()
            }
        }
        "katachi-script" {
            description = "katachi-script モジュールと、その公開パッケージの説明"
            "Module.md".file()
        }
    }
}

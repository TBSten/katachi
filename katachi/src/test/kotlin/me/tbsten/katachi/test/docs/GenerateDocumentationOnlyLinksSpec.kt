package me.tbsten.katachi.test.docs

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import me.tbsten.katachi.docs.DocumentationFormat
import me.tbsten.katachi.docs.DocumentationMode
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.description

/**
 * The links of a page written with [me.tbsten.katachi.docs.GenerateDocumentation.Args.only]: one
 * to a page that is in the directory stays, one to a page that is not becomes plain text.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class GenerateDocumentationOnlyLinksSpec : FreeSpec({
    "空のディレクトリへ書くとき" - {
        "書かなかったページへのリンクは、文字だけになる" {
            withTempDirectory { output ->
                selectionArchitecture.runDocs(output, "App.Feature.Screen")

                val page = File(output, "App/Feature/Screen.md").readText()
                linkTargetsIn(page).shouldBeEmpty()
                page shouldContain "App"
                page shouldContain "Feature"
            }
        }

        "一緒に書いたページへのリンクは残る" {
            withTempDirectory { output ->
                selectionArchitecture.runDocs(output, "App.Feature", "App.Feature.Screen")

                linkTargetsIn(File(output, "App/Feature/README.md").readText()) shouldContainExactly listOf("./Screen.md")
            }
        }

        "Html でも、行き先の無いリンクは残らない" {
            withTempDirectory { output ->
                selectionArchitecture.runDocs(output, "App.Feature", "App.Feature.Screen", format = DocumentationFormat.Html)

                val page = File(output, "App/Feature/README.html").readText()
                page shouldContain "Screen.html"
                page shouldNotContain "ViewModel.html"
                page shouldNotContain "../README.html"
            }
        }

        "description に手で書いたリンクも、行き先のページが無ければ文字だけになる。外へのリンクは残る" {
            val arch = architecture {
                "Repository".role { }
                "UseCase".role {
                    description = "[Repository](Repository.md) を呼ぶ。[公式](https://example.com/guide.md) も参照。"
                }
            }

            withTempDirectory { output ->
                arch.runDocs(output, "UseCase")

                File(output, "UseCase.md").readText() shouldContain
                    "Repository を呼ぶ。[公式](https://example.com/guide.md) も参照。"
            }
        }
    }

    "全部のページがあるディレクトリへ書くとき" - {
        listOf(DocumentationFormat.Markdown, DocumentationFormat.Html).forEach { format ->
            "$format: 全部を書いたときと 1 文字も変わらず、そのあとの check も通る" {
                withTempDirectory { output ->
                    selectionArchitecture.runDocs(output, format = format)
                    val before = output.contentByPath()

                    selectionArchitecture.runDocs(output, "App.Feature.**", "Entry", format = format)

                    output.contentByPath() shouldBe before
                    selectionArchitecture.runDocs(output, mode = DocumentationMode.Check, format = format)
                }
            }
        }
    }
})

private fun File.contentByPath(): Map<String, String> = relativeFilePaths().associateWith { File(this, it).readText() }

private fun linkTargetsIn(markdown: String): List<String> =
    Regex("""]\(([^)]+)\)""").findAll(markdown).map { it.groupValues[1] }.distinct().toList()

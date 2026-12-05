package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import java.io.File
import me.tbsten.katachi.docs.DocumentationFormat
import me.tbsten.katachi.docs.DocumentationMode
import me.tbsten.katachi.docs.GenerateDocumentation
import me.tbsten.katachi.docs.KatachiStaleDocumentationException
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.processor.decodeFromStringMap
import me.tbsten.katachi.processor.internal.FakeArchitectureProcessContext
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/**
 * [GenerateDocumentation.Args.format]: what each format leaves in the directory, that a run of one
 * format does not touch the pages of another, and that a check compares in the format it is given.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class GenerateDocumentationFormatSpec : FreeSpec({
    val arch = architecture {
        "domain".group { "UseCase".role { summary = "1つの振る舞い" } }
    }

    "--arg" - {
        "format=html と format=json が DocumentationFormat になる" {
            decodeFromStringMap(GenerateDocumentation.argsSerializer, mapOf("format" to "html")) shouldBe
                GenerateDocumentation.Args(format = DocumentationFormat.Html)
            decodeFromStringMap(GenerateDocumentation.argsSerializer, mapOf("format" to "json")) shouldBe
                GenerateDocumentation.Args(format = DocumentationFormat.Json)
        }

        "渡さなければ Markdown のまま" {
            GenerateDocumentation.Args().format shouldBe DocumentationFormat.Markdown
        }
    }

    "書き出し" - {
        "Markdown は今までどおり .md のページ" {
            withTempDirectory { output ->
                arch.run(output, DocumentationFormat.Markdown)

                output.relativeFilePaths() shouldContainExactly
                    listOf("README.md", "domain/README.md", "domain/UseCase.md")
            }
        }

        "Html は同じ名前の .html のページ" {
            withTempDirectory { output ->
                arch.run(output, DocumentationFormat.Html)

                output.relativeFilePaths() shouldContainExactly
                    listOf("README.html", "domain/README.html", "domain/UseCase.html")
                File(output, "domain/UseCase.html").readText() shouldStartWith "<!DOCTYPE html>"
            }
        }

        "Html のページ同士のリンクは .html を指す" {
            withTempDirectory { output ->
                arch.run(output, DocumentationFormat.Html)

                File(output, "domain/README.html").readText() shouldContain "UseCase.html"
            }
        }

        "Json は architecture.json 1 つ" {
            withTempDirectory { output ->
                arch.run(output, DocumentationFormat.Json)

                output.relativeFilePaths() shouldContainExactly listOf("architecture.json")
                File(output, "architecture.json").readText() shouldContain "\"schemaVersion\": 1"
            }
        }
    }

    "ほかの形式のファイル" - {
        "Html を書いても .md には触らない（逆も同じ）" {
            withTempDirectory { output ->
                arch.run(output, DocumentationFormat.Markdown)
                arch.run(output, DocumentationFormat.Html)
                arch.run(output, DocumentationFormat.Json)

                output.relativeFilePaths() shouldContainExactly listOf(
                    "README.html",
                    "README.md",
                    "architecture.json",
                    "domain/README.html",
                    "domain/README.md",
                    "domain/UseCase.html",
                    "domain/UseCase.md",
                )
            }
        }

        "同じ形式で定義から無くなったページは消える" {
            withTempDirectory { output ->
                arch.run(output, DocumentationFormat.Html)
                architecture { "Other".role { } }.run(output, DocumentationFormat.Html)

                output.relativeFilePaths() shouldContainExactly listOf("Other.html", "README.html")
            }
        }
    }

    "Check" - {
        "書いたばかりの Html は最新" {
            withTempDirectory { output ->
                arch.run(output, DocumentationFormat.Html)

                arch.run(output, DocumentationFormat.Html, DocumentationMode.Check)
            }
        }

        "Html が古ければ差分を失敗として返す" {
            withTempDirectory { output ->
                arch.run(output, DocumentationFormat.Html)
                File(output, "domain/UseCase.html").writeText("old")

                shouldThrow<KatachiStaleDocumentationException> {
                    arch.run(output, DocumentationFormat.Html, DocumentationMode.Check)
                }.different shouldContainExactly listOf("domain/UseCase.html")
            }
        }

        "Json が無ければ missing" {
            withTempDirectory { output ->
                shouldThrow<KatachiStaleDocumentationException> {
                    arch.run(output, DocumentationFormat.Json, DocumentationMode.Check)
                }.missing shouldContainExactly listOf("architecture.json")
            }
        }

        "Markdown だけがあるディレクトリを Html で Check すると、Html が missing" {
            withTempDirectory { output ->
                arch.run(output, DocumentationFormat.Markdown)

                shouldThrow<KatachiStaleDocumentationException> {
                    arch.run(output, DocumentationFormat.Html, DocumentationMode.Check)
                }.missing shouldContainExactly listOf("README.html", "domain/README.html", "domain/UseCase.html")
            }
        }
    }
})

private fun Architecture.run(
    output: File,
    format: DocumentationFormat,
    mode: DocumentationMode = DocumentationMode.Write,
) {
    GenerateDocumentation.process(
        FakeArchitectureProcessContext(
            architecture = this,
            args = GenerateDocumentation.Args(outputDir = output.path, mode = mode, format = format),
            fileSystem = ForbiddenFileSystem,
        ),
    ).getOrThrow()
}

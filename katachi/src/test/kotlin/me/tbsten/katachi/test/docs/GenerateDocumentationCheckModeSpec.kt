package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import java.nio.file.Files
import me.tbsten.katachi.docs.GenerateDocumentation
import me.tbsten.katachi.docs.KatachiStaleDocumentationException
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture

/** Writes this definition's documentation into [output], reading nothing of the project. */
private fun Architecture.generateDocumentation(output: File): Unit =
    GenerateDocumentation.process(writeContextFor(this, output)).getOrThrow()

/** Compares this definition's documentation against [output] without writing anything. */
private fun Architecture.checkDocumentation(output: File): Result<Unit> =
    GenerateDocumentation.process(checkContextFor(this, output))

/** The failure [checkDocumentation] answers with, which it has to answer rather than throw. */
private fun Architecture.staleDocumentation(output: File): KatachiStaleDocumentationException =
    checkDocumentation(output).exceptionOrNull().shouldBeInstanceOf<KatachiStaleDocumentationException>()

/** Generating documentation with `mode=check`. */
class GenerateDocumentationCheckModeSpec : FreeSpec({
    "mode=check" - {
        "生成物が最新なら何も起きない" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                arch.generateDocumentation(output)
                val context = checkContextFor(arch, output)

                GenerateDocumentation.process(context).getOrThrow()

                context.logs.last() shouldBe "file://${output.invariantSeparatorsPath} is up to date."
            }
        }

        "食い違いは投げずに failure で返す" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                arch.generateDocumentation(output)
                File(output, "README.md").writeText("# 手で書き換えた\n")

                val result = shouldNotThrowAny { arch.checkDocumentation(output) }

                withClue("答えが No であることは、仕事ができなかったこととは別に返す") {
                    result.exceptionOrNull().shouldBeInstanceOf<KatachiStaleDocumentationException>()
                }
            }
        }

        "欠けているページが報告される" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                arch.generateDocumentation(output)
                File(output, "domain/UseCase.md").delete()

                val failure = arch.staleDocumentation(output)

                failure.missing shouldContainExactly listOf("domain/UseCase.md")
                failure.message.orEmpty() shouldContain "[missing]   file://${output.invariantSeparatorsPath}/domain/UseCase.md"
            }
        }

        "中身が違うページが報告される" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                arch.generateDocumentation(output)
                File(output, "README.md").writeText("# 手で書き換えた\n")

                val failure = arch.staleDocumentation(output)

                failure.different shouldContainExactly listOf("README.md")
                failure.message.orEmpty() shouldContain "[different] file://${output.invariantSeparatorsPath}/README.md"
            }
        }

        "もう生成しないページが余分として報告される" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                arch.generateDocumentation(output)
                File(output, "domain/Interactor.md").writeText("# 消えた役割\n")

                val failure = arch.staleDocumentation(output)

                failure.extra shouldContainExactly listOf("domain/Interactor.md")
                failure.message.orEmpty() shouldContain "[extra]     file://${output.invariantSeparatorsPath}/domain/Interactor.md"
            }
        }

        "大文字小文字だけが違う前の名前のページは、欠けているページと余分なページとして報告される" {
            withTempDirectory { output ->
                architecture { "domain".group { "UseCase".role { } } }.generateDocumentation(output)

                val failure = architecture { "Domain".group { "UseCase".role { } } }.staleDocumentation(output)

                withClue("区別しないファイルシステムで Domain/UseCase.md を開けても、ディレクトリにある名前は domain/UseCase.md") {
                    failure.missing shouldContainExactlyInAnyOrder listOf("Domain/README.md", "Domain/UseCase.md")
                    failure.extra shouldContainExactly listOf("domain/README.md", "domain/UseCase.md")
                }
            }
        }

        "大文字小文字だけが違うパスでも、生成するページと同じファイルなら余分に数えない" {
            val arch = architecture { "Domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                arch.generateDocumentation(output)
                // Hard links list each page under both spellings as one file, so the `domain/` ones
                // are the generated pages themselves, not what a rename left behind. Only a file
                // system that keeps the two spellings apart can list both.
                if (output.distinguishesCase()) {
                    File(output, "domain").mkdirs()
                    for (page in listOf("README.md", "UseCase.md")) {
                        Files.createLink(File(output, "domain/$page").toPath(), File(output, "Domain/$page").toPath())
                    }
                }

                shouldNotThrowAny { arch.checkDocumentation(output).getOrThrow() }
            }
        }

        "3種類は1つの例外にまとめて載る" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                arch.generateDocumentation(output)
                File(output, "domain/UseCase.md").delete()
                File(output, "README.md").writeText("# 手で書き換えた\n")
                File(output, "domain/Interactor.md").writeText("# 消えた役割\n")

                val failure = arch.staleDocumentation(output)

                withClue("1件ずつ落ちると、直すのに3往復かかる") {
                    failure.message.orEmpty().lines().first() shouldBe
                        "3 documentation pages under file://${output.invariantSeparatorsPath} are not what this " +
                        "definition produces: 1 missing, 1 different, 1 extra."
                }
                failure.outputDir shouldBe output.path
            }
        }

        "出力先がまだ無ければ、全ページが欠けていると報告される" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                val absent = File(output, "never-generated")

                val failure = arch.staleDocumentation(absent)

                failure.missing shouldContainExactly listOf(
                    "README.md",
                    "domain/README.md",
                    "domain/UseCase.md",
                )
            }
        }

        "1文字も書かない" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                arch.generateDocumentation(output)
                File(output, "README.md").writeText("# 手で書き換えた\n")
                File(output, "domain/Interactor.md").writeText("# 消えた役割\n")

                arch.staleDocumentation(output)

                withClue("比べるだけなので、余分なページも書き換えた中身もそのまま残る") {
                    output.relativeFilePaths() shouldContainExactly listOf(
                        "README.md",
                        "domain/Interactor.md",
                        "domain/README.md",
                        "domain/UseCase.md",
                    )
                    File(output, "README.md").readText() shouldBe "# 手で書き換えた\n"
                }
            }
        }
    }
})

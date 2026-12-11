package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import me.tbsten.katachi.docs.GenerateDocumentation
import me.tbsten.katachi.docs.KatachiDocumentIoException
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/** Writes this definition's documentation into [output], reading nothing of the project. */
private fun Architecture.generateDocumentation(output: File): Unit =
    GenerateDocumentation.process(writeContextFor(this, output)).getOrThrow()

/** Reads better than nesting a `readText()` inside the clue every one of these needs. */
private infix fun File.shouldContainText(text: String) {
    withClue("$path:\n${readText()}") { readText().contains(text) shouldBe true }
}

/** The log of written pages, independence from the check, and `process` answering without throwing. */
class GenerateDocumentationLogSpec : FreeSpec({
    "書いたページのログは木になる" - {
        "ネストした group は段が深くなり、同じディレクトリ名は1度しか出ない" {
            val arch = architecture {
                "ui".group {
                    "Screen".role { }
                    "parts".group { "Button".role { }; "Icon".role { } }
                }
                "data".group { "Repository".role { } }
            }

            withTempDirectory { output ->
                val context = writeContextFor(arch, output)

                GenerateDocumentation.process(context).getOrThrow()

                context.logs.drop(1) shouldContainExactly listOf(
                    "README.md",
                    "ui/",
                    "  README.md",
                    "  Screen.md",
                    "  parts/",
                    "    README.md",
                    "    Button.md",
                    "    Icon.md",
                    "data/",
                    "  README.md",
                    "  Repository.md",
                )
            }
        }

        "ページが1枚だけならディレクトリの行は出ない" {
            val arch = architecture { }

            withTempDirectory { output ->
                val context = writeContextFor(arch, output)

                GenerateDocumentation.process(context).getOrThrow()

                context.logs.drop(1) shouldContainExactly listOf("README.md")
            }
        }
    }

    "検査とは独立している" - {
        "制約は1つも評価されない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("走らせてはいけない制約") { error("この制約は評価されたら失敗する") }
                        layout { "domain" { "*UseCase.kt".file() } }
                    }
                }
            }

            withTempDirectory { output ->
                withClue("評価されたら error() が投げるので、例外が出ないことが証拠になる") {
                    arch.generateDocumentation(output)
                }

                File(output, "domain/UseCase.md") shouldContainText "## Constraints"
            }
        }

        "プロジェクトのファイルを1つも読まない" {
            val arch = architecture { "domain".group { "UseCase".role { layout { "domain" { "*.kt".file() } } } } }

            withTempDirectory { output ->
                withClue("読んだら ForbiddenFileSystem が投げる。違反があっても生成が通るのはこれが理由") {
                    arch.generateDocumentation(output)
                }
            }
        }
    }

    "process は投げずに答える" - {
        "書き込めない出力先は failure として返す" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { directory ->
                // A regular file where the output directory should be: nothing can be written below it.
                val output = File(directory, "not-a-directory").apply { writeText("") }

                val result = shouldNotThrowAny {
                    GenerateDocumentation.process(writeContextFor(arch, output))
                }

                result.exceptionOrNull().shouldBeInstanceOf<KatachiDocumentIoException>()
            }
        }
    }
})

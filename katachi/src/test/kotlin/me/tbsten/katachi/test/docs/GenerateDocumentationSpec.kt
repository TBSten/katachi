package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.io.File
import me.tbsten.katachi.docs.GenerateDocumentation
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/** Writes this definition's documentation into [output], reading nothing of the project. */
private fun Architecture.generateDocumentation(output: File): Unit =
    GenerateDocumentation.process(writeContextFor(this, output)).getOrThrow()

/**
 * The shell of documentation generation: what reaches the disk, and what it says while doing it.
 *
 * What is *on* a page belongs to [ContainerPageSpec] and [RolePageSpec]; every spec here runs
 * against [ForbiddenFileSystem], so each of them also says, without repeating it, that writing
 * the pages reads nothing of the project through katachi's own file system.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class GenerateDocumentationSpec : FreeSpec({
    "書き出し" - {
        "ページ一式が組み立てたとおりのパスと中身で書き出される" {
            val arch = architecture {
                "domain".group {
                    title = "ドメイン"
                    "UseCase".role { title = "ユースケース" }
                }
            }

            withTempDirectory { output ->
                arch.generateDocumentation(output)

                output.relativeFilePaths() shouldContainExactly listOf(
                    "README.md",
                    "domain/README.md",
                    "domain/UseCase.md",
                )
                for ((path, content) in arch.documents()) {
                    withClue(path) { File(output, path).readText() shouldBe content }
                }
            }
        }

        "出力先のディレクトリがまだ無ければ作られる" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                val nested = File(output, "build/katachi/docs")
                arch.generateDocumentation(nested)

                nested.relativeFilePaths() shouldContainExactly listOf(
                    "README.md",
                    "domain/README.md",
                    "domain/UseCase.md",
                )
            }
        }

        "引数を省略すると build/katachi/docs に出る" {
            withClue("JavaExec はタスクの属するモジュールで起動するので、そこからの相対") {
                GenerateDocumentation.Args().outputDir shouldBe "build/katachi/docs"
            }
        }

        "宣言から消えた役割のページは削除される" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                File(output, "domain").mkdirs()
                File(output, "domain/Interactor.md").writeText("# 消えた役割\n")

                arch.generateDocumentation(output)

                withClue("残しておくと、どこからもリンクされないページを読み手が拾ってしまう") {
                    output.relativeFilePaths() shouldContainExactly listOf(
                        "README.md",
                        "domain/README.md",
                        "domain/UseCase.md",
                    )
                }
            }
        }

        "group の名前の大文字小文字だけを変えたら、前の名前のページは残らない" {
            withTempDirectory { output ->
                architecture { "domain".group { "UseCase".role { } } }.generateDocumentation(output)
                val renamed = architecture { "Domain".group { "UseCase".role { } } }
                val context = writeContextFor(renamed, output)

                GenerateDocumentation.process(context).getOrThrow()

                withClue("大文字小文字を区別しないファイルシステムでも、domain/ の綴りのまま残さない（DocumentFilesSpec）") {
                    output.relativeFilePaths() shouldContainExactly listOf(
                        "Domain/README.md",
                        "Domain/UseCase.md",
                        "README.md",
                    )
                }
                for ((path, content) in renamed.documents()) {
                    withClue(path) { File(output, path).readText() shouldBe content }
                }
                context.logs.filter { it.startsWith("Removed ") } shouldContainExactly listOf(
                    "Removed file://${output.invariantSeparatorsPath}/domain/README.md, which this definition no longer produces.",
                    "Removed file://${output.invariantSeparatorsPath}/domain/UseCase.md, which this definition no longer produces.",
                )
            }
        }

        "katachi が書かない拡張子のファイルは消さない" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                File(output, "diagram.png").writeText("not a page")
                File(output, "notes.txt").writeText("hand written")

                arch.generateDocumentation(output)

                withClue("消してよいと言い切れるのは katachi 自身が書く .md だけ") {
                    output.relativeFilePaths() shouldContainExactly listOf(
                        "README.md",
                        "diagram.png",
                        "domain/README.md",
                        "domain/UseCase.md",
                        "notes.txt",
                    )
                }
            }
        }

        "削除で空になったディレクトリも残さない" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                File(output, "legacy/deep").mkdirs()
                File(output, "legacy/deep/Old.md").writeText("# 消えた group\n")

                arch.generateDocumentation(output)

                File(output, "legacy").exists() shouldBe false
            }
        }

        "出力ルート自体は、生成物が1枚も無くても消さない" {
            withTempDirectory { output ->
                architecture { }.generateDocumentation(output)

                withClue("outputDir は利用者が指したディレクトリで、katachi が消してよいものではない") {
                    output.isDirectory shouldBe true
                }
            }
        }

        "書いたページも消したページも context.log に出る" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            withTempDirectory { output ->
                File(output, "Stale.md").writeText("# 古いページ\n")
                val context = writeContextFor(arch, output)

                GenerateDocumentation.process(context).getOrThrow()

                context.logs shouldContainExactly listOf(
                    "Writing 3 pages to file://${output.invariantSeparatorsPath}",
                    "Removed file://${output.invariantSeparatorsPath}/Stale.md, which this definition no longer produces.",
                    "README.md",
                    "domain/",
                    "  README.md",
                    "  UseCase.md",
                )
            }
        }
    }
})

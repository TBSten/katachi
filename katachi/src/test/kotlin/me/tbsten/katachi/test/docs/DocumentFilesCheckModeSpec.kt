package me.tbsten.katachi.test.docs

import com.google.common.jimfs.Configuration
import com.google.common.jimfs.Jimfs
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.writeText
import me.tbsten.katachi.docs.internal.DocumentDifference
import me.tbsten.katachi.docs.internal.compareDocuments
import me.tbsten.katachi.docs.internal.writeDocuments
import me.tbsten.katachi.dsl.architecture

/** Runs [block] on a directory of a fresh in-memory file system that ignores case but keeps it, like APFS. */
private fun <R> withCaseInsensitiveOutput(block: (Path) -> R): R =
    Jimfs.newFileSystem(Configuration.osX()).use { block(it.getPath("/work/docs")) }

/** Runs [block] on a directory of a fresh in-memory file system that keeps `Api.md` and `API.md` apart, like Linux. */
private fun <R> withCaseSensitiveOutput(block: (Path) -> R): R =
    Jimfs.newFileSystem(Configuration.unix()).use { block(it.getPath("/work/docs")) }

private fun DocumentDifference.summary(): List<List<String>> = listOf(missing, different, extra)

/** `mode=check` and an empty outputDir for the written document files. */
class DocumentFilesCheckModeSpec : FreeSpec({
    "mode=check" - {
        "README は ./API.md を指すのにページが Api.md の綴りで残っていれば、欠けているページと余分なページとして報告される" {
            withCaseInsensitiveOutput { output ->
                val pages = architecture { "API".role { } }.documents()
                // What a write that kept the old spelling leaves behind: the new pages, API.md named Api.md.
                output.createDirectories()
                output.resolve("README.md").writeText(pages.getValue("README.md"))
                output.resolve("Api.md").writeText(pages.getValue("API.md"))

                val difference = compareDocuments(output, pages)

                withClue("API.md を開けば Api.md の中身が読めても、ディレクトリにある名前は Api.md") {
                    difference.missing shouldContainExactly listOf("API.md")
                    difference.different.shouldBeEmpty()
                    difference.extra shouldContainExactly listOf("Api.md")
                }
            }
        }

        "group のディレクトリが前の綴りで残っていても、同じく報告される" {
            withCaseInsensitiveOutput { output ->
                val pages = architecture { "API".group { "Endpoint".role { } } }.documents()
                output.resolve("Api").createDirectories()
                output.resolve("README.md").writeText(pages.getValue("README.md"))
                output.resolve("Api/README.md").writeText(pages.getValue("API/README.md"))
                output.resolve("Api/Endpoint.md").writeText(pages.getValue("API/Endpoint.md"))

                val difference = compareDocuments(output, pages)

                difference.missing shouldContainExactlyInAnyOrder listOf("API/README.md", "API/Endpoint.md")
                difference.different.shouldBeEmpty()
                difference.extra shouldContainExactly listOf("Api/Endpoint.md", "Api/README.md")
            }
        }

        "区別するファイルシステムと同じ食い違いを報告する" {
            val pages = architecture { "API".role { } }.documents()
            val leftBehind: (Path) -> DocumentDifference = { output ->
                output.createDirectories()
                output.resolve("README.md").writeText(pages.getValue("README.md"))
                output.resolve("Api.md").writeText(pages.getValue("API.md"))
                compareDocuments(output, pages)
            }

            val sensitive = withCaseSensitiveOutput(leftBehind)
            val insensitive = withCaseInsensitiveOutput(leftBehind)

            withClue("macOS で最新と言われたものが、Linux の CI で古いと言われないように") {
                insensitive.summary() shouldBe sensitive.summary()
            }
        }
    }

    "空の outputDir" - {
        "作業ディレクトリにある .md は消さず、そこにページも書かない" {
            Jimfs.newFileSystem(Configuration.osX()).use { fileSystem ->
                val workingDirectory = fileSystem.getPath("").toAbsolutePath()
                workingDirectory.resolve("notes.md").writeText("hand written")

                writeDocuments(fileSystem.getPath(""), architecture { "Api".role { } }.documents()) { }

                withClue("空のパスは Path では作業ディレクトリを指すが、katachi の出力先として指されたわけではない") {
                    workingDirectory.resolve("notes.md").exists() shouldBe true
                    workingDirectory.resolve("README.md").exists() shouldBe false
                }
            }
        }
    }
})

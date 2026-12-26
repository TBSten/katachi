package me.tbsten.katachi.test.architecture.spec

import me.tbsten.katachi.test.architecture.projectArchitecture
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.ints.shouldBeGreaterThan
import java.io.File
import java.nio.file.Files
import me.tbsten.katachi.docs.GenerateDocumentation
import me.tbsten.katachi.processor.process

class DocumentationGenerationSpec : FreeSpec({
    "この定義のドキュメントが最後まで生成できる" {
        withTemporaryOutput { output ->
            projectArchitecture.process(
                GenerateDocumentation,
                GenerateDocumentation.Args(outputDir = output.path),
            )

            val pages = output.walkTopDown()
                .filter { it.isFile }
                .map { it.toRelativeString(output).replace(File.separatorChar, '/') }
                .toList()

            withClue("生成されたページ:\n${pages.sorted().joinToString("\n")}") {
                pages.size shouldBeGreaterThan 20
                pages shouldContainAll listOf(
                    "README.md",
                    "Library/README.md",
                    "Library/LibraryCore/Api/Processor/BuildInProcessors.md",
                )
            }
        }
    }
})

private fun <R> withTemporaryOutput(block: (File) -> R): R {
    val directory = Files.createTempDirectory("katachi-architecture-docs").toFile()
    return try {
        block(directory)
    } finally {
        directory.deleteRecursively()
    }
}

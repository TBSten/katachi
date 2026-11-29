package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import java.io.File
import me.tbsten.katachi.docs.DocumentationMode
import me.tbsten.katachi.docs.GenerateDocumentation
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.processor.KatachiInvalidProcessorArgException
import me.tbsten.katachi.processor.KatachiUnknownProcessorArgException
import me.tbsten.katachi.processor.decodeFromStringMap
import me.tbsten.katachi.processor.internal.FakeArchitectureProcessContext
import me.tbsten.katachi.processor.internal.checkNoUnknownArgs
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/** Continues [GenerateDocumentationSpec]. */
class GenerateDocumentationPart5Spec : FreeSpec({
    "--arg" - {
        "mode=check が DocumentationMode になる" {
            decodeFromStringMap(GenerateDocumentation.argsSerializer, mapOf("mode" to "check")) shouldBe
                GenerateDocumentation.Args(mode = DocumentationMode.Check)
        }

        "mode=write も書ける" {
            decodeFromStringMap(GenerateDocumentation.argsSerializer, mapOf("mode" to "write")) shouldBe
                GenerateDocumentation.Args(mode = DocumentationMode.Write)
        }

        "outputDir はそのまま文字列として渡る" {
            decodeFromStringMap(
                GenerateDocumentation.argsSerializer,
                mapOf("outputDir" to "docs/architecture"),
            ) shouldBe GenerateDocumentation.Args(outputDir = "docs/architecture")
        }

        "ルートの見出しは --arg では変えられない" {
            // 定義が唯一の置き場になったので、rootTitle / rootDescription という引数は無い。
            shouldThrow<KatachiUnknownProcessorArgException> {
                checkNoUnknownArgs(
                    selected = listOf("docs" to GenerateDocumentation),
                    context = FakeArchitectureProcessContext(
                        architecture = architecture { },
                        args = Unit,
                        fileSystem = ForbiddenFileSystem,
                        rawArgs = mapOf("rootTitle" to "myapp"),
                    ),
                    values = mapOf("rootTitle" to "myapp"),
                )
            }.unknown shouldBe setOf("rootTitle")
        }

        "1つも渡さなければ全部が既定値になる" {
            decodeFromStringMap(GenerateDocumentation.argsSerializer, emptyMap()) shouldBe
                GenerateDocumentation.Args()
        }

        "定義に書いた title が見出しに出る" {
            val arch = architecture { title = "myapp" }

            withTempDirectory { output ->
                GenerateDocumentation.process(
                    FakeArchitectureProcessContext(
                        architecture = arch,
                        args = GenerateDocumentation.Args(outputDir = output.path),
                        fileSystem = ForbiddenFileSystem,
                    ),
                ).getOrThrow()

                File(output, "README.md").readText() shouldBe "# myapp documentation\n"
            }
        }

        "知らない mode は例外になる" {
            withClue("Write / Check という Kotlin 側の綴りではなく、--arg に書く綴りで受ける") {
                shouldThrow<KatachiInvalidProcessorArgException> {
                    decodeFromStringMap(GenerateDocumentation.argsSerializer, mapOf("mode" to "Check"))
                }
            }
        }
    }
})

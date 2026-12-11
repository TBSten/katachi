package me.tbsten.katachi.test.template

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.io.File
import java.nio.file.Files
import me.tbsten.katachi.template.KatachiTemplateEscapesProjectException
import me.tbsten.katachi.template.KatachiTemplateTargetNotAFileException
import me.tbsten.katachi.template.OnExisting
import me.tbsten.katachi.template.internal.writeTemplateFiles

/** The two files every spec below writes, in declaration order. */
private val FILES: Map<String, String> = linkedMapOf(
    "useCase/GetUserUseCase.kt" to "interface GetUserUseCase",
    "useCase/GetUserUseCaseImpl.kt" to "class GetUserUseCaseImpl",
)

private fun File.write(path: String, content: String) {
    val file = File(this, path)
    file.parentFile?.mkdirs()
    file.writeText(content)
}

/** A target that is not a file, and links that lead outside. */
class TemplateOutputLinkSpec : FreeSpec({
    "的がファイルでないとき" - {
        "ディレクトリが居座っていれば、overwrite でも1つも書かずに落ちる" {
            withTempProject { root ->
                // A package directory where the layout says a file goes. Replacing it would take
                // the files inside with it, and those are not this run's to move.
                root.write("useCase/GetUserUseCase.kt/Inner.kt", "someone else's code")

                val thrown = shouldThrow<KatachiTemplateTargetNotAFileException> {
                    writeTemplateFiles(root, FILES, OnExisting.Overwrite) { }
                }

                thrown.blocked shouldContainExactly listOf("useCase/GetUserUseCase.kt")
                File(root, "useCase/GetUserUseCase.kt/Inner.kt").readText() shouldBe
                    "someone else's code"
                File(root, "useCase/GetUserUseCaseImpl.kt").exists() shouldBe false
            }
        }
    }

    "リンクで外へ出るとき" - {
        "シンボリックリンク越しにプロジェクトの外へは書かない" {
            withTempProject { root ->
                withTempProject { outside ->
                    File(outside, "GetUserUseCase.kt").writeText("written by hand, outside")
                    // `useCase` resolves out of the project. The declared path stays relative, so
                    // the check that reads the path alone cannot see this.
                    Files.createSymbolicLink(File(root, "useCase").toPath(), outside.toPath())

                    val thrown = shouldThrow<KatachiTemplateEscapesProjectException> {
                        writeTemplateFiles(root, FILES, OnExisting.Overwrite) { }
                    }

                    thrown.path shouldBe "useCase/GetUserUseCase.kt"
                    File(outside, "GetUserUseCase.kt").readText() shouldBe "written by hand, outside"
                    File(outside, "GetUserUseCaseImpl.kt").exists() shouldBe false
                }
            }
        }

        "プロジェクトの中を指すリンクは通す" {
            withTempProject { root ->
                File(root, "real").mkdirs()
                Files.createSymbolicLink(File(root, "useCase").toPath(), File(root, "real").toPath())

                writeTemplateFiles(root, FILES, OnExisting.Fail) { } shouldBe true

                File(root, "real/GetUserUseCase.kt").readText() shouldBe "interface GetUserUseCase"
            }
        }
    }
})

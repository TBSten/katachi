package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.test.check.repositoryOf

/**
 * What a [FileConstraintCheck]'s block receives as `subject`: the files it covers, and every file the walk saw.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.check` にしてはいけない（FileConstraintCheckSpec と同じ理由）。
 */
class FileConstraintSubjectSpec : FreeSpec({
    "subject" - {
        "subject は覆ったファイルだけを walk 順で受け取る" {
            val recording = RecordingFileConstraint()
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("alpha only", check = recording)
                                "*.kt".file()
                            }
                            "beta" / "*.kt".file()
                        }
                    }
                }
            }

            arch.validate(
                repositoryOf {
                    "alpha" { "B.kt"(); "A.kt"() }
                    "beta" { "C.kt"() }
                },
                FileConstraintCheck(),
            ).shouldBeEmpty()

            val subject = recording.subjects.single()
            subject.files shouldBe listOf("alpha/A.kt", "alpha/B.kt")
            subject.role.qualifiedName shouldBe "domain.UseCase"
            subject.name shouldBe "alpha only"
            subject.paths shouldBe listOf("alpha")
            subject.projectRoot shouldBe "/repo"
        }

        "subject.projectFiles は walk が見たファイルを、ほかの役割のものも役割の無いものも walk 順で持つ" {
            val recording = RecordingFileConstraint()
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("alpha only", check = recording)
                                "*.kt".file()
                            }
                            "build".ignore()
                        }
                    }
                    "Repository".role {
                        layout { "beta" / "*.kt".file() }
                    }
                }
            }

            arch.validate(
                repositoryOf {
                    "alpha" { "B.kt"(); "A.kt"(); "notes.txt"() }
                    "beta" { "C.kt"() }
                    "build" { "Generated.kt"() }
                    "stray" { "D.kt"() }
                },
                FileConstraintCheck(),
            ).labels() shouldBe listOf("[UnexpectedFile] alpha/notes.txt", "[UnexpectedDirectory] stray")

            val subject = recording.subjects.single()
            subject.files shouldBe listOf("alpha/A.kt", "alpha/B.kt")
            // An ignored directory and one no role declares are never entered, so nothing below them is listed.
            subject.projectFiles shouldBe listOf("alpha/A.kt", "alpha/B.kt", "alpha/notes.txt", "beta/C.kt")
        }

        "subject.projectFilesByRole は定義のすべての役割を宣言順に持ち、ファイルの無い役割は空・重なったファイルは両方に載る" {
            val recording = RecordingFileConstraint()
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("alpha only", check = recording)
                                "*.kt".file()
                            }
                        }
                    }
                    "Repository".role { layout { "beta" / "*.kt".file() } }
                    "Shared".role { layout { "alpha" / "A.kt".file() } }
                    "Later".role { layout { "gamma" / "*.kt".file() } }
                }
            }

            arch.validate(
                repositoryOf {
                    "alpha" { "B.kt"(); "A.kt"(); "notes.txt"() }
                    "beta" { "C.kt"() }
                },
                FileConstraintCheck(),
            ).labels() shouldBe listOf("[UnexpectedFile] alpha/notes.txt", "[AmbiguousLayout] alpha/A.kt")

            val subject = recording.subjects.single()
            subject.projectFilesByRole.mapKeys { it.key.qualifiedName }.toList() shouldBe listOf(
                "domain.UseCase" to listOf("alpha/A.kt", "alpha/B.kt"),
                "domain.Repository" to listOf("beta/C.kt"),
                "domain.Shared" to listOf("alpha/A.kt"),
                "domain.Later" to emptyList(),
            )
        }
    }
})

package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraint

/** How a file constraint's violations are put together. */
class FileConstraintViolationSpec : FreeSpec({
    "違反の組み立て" - {
        "同じ宣言を2回返しても1件、別の宣言なら2件" {
            val twice = FileConstraint { subject ->
                subject.files.flatMap {
                    listOf(
                        FileConstraintFailure(it, declaration = "Helper", line = 12),
                        FileConstraintFailure(it, declaration = "Helper", line = 12),
                        FileConstraintFailure(it, declaration = "Other", line = 20),
                    )
                }
            }
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout { "alpha" { fileConstraint("dup", check = twice); "*.kt".file() } }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())
                .unsatisfied().map { "${it.declaration}:${it.line}" } shouldBe
                listOf("Helper:12", "Other:20")
        }

        "バックエンドが逆順で答えても walk 順に並ぶ" {
            val reversed = FileConstraint { subject ->
                subject.files.reversed().map { FileConstraintFailure(it) }
            }
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout { "alpha" { fileConstraint("rev", check = reversed); "*.kt".file() } }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "A.kt"(); "B.kt"() } }, FileConstraintCheck())
                .labels() shouldBe listOf(
                "[UnsatisfiedFileConstraint] alpha/A.kt",
                "[UnsatisfiedFileConstraint] alpha/B.kt",
            )
        }

        "配置違反と制約違反が1回の validate の1レポートに種別順で並ぶ" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("no helper", check = rejecting("alpha/Helper.kt"))
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            val violations = arch.validate(
                repositoryOf {
                    "alpha" { "Helper.kt"() }
                    "notes.md"()
                },
                FileConstraintCheck(),
            )

            violations.labels() shouldBe listOf(
                "[UnexpectedFile] notes.md",
                "[UnsatisfiedFileConstraint] alpha/Helper.kt",
            )
            violations.report().lines().first() shouldBe
                "Katachi check failed: 2 violations (Unexpected: 1, FileConstraint: 1)"
        }

        "FileConstraintCheck を2つ渡しても違反は倍にならない" {
            val recording = RecordingFileConstraint { subject ->
                subject.files.map { FileConstraintFailure(it) }
            }
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout { "alpha" { fileConstraint("once", check = recording); "*.kt".file() } }
                    }
                }
            }

            arch.validate(
                repositoryOf { "alpha" { "A.kt"() } },
                FileConstraintCheck(),
                FileConstraintCheck(),
            ).labels() shouldBe listOf("[UnsatisfiedFileConstraint] alpha/A.kt")
            recording.subjects.size shouldBe 1
        }
    }
})

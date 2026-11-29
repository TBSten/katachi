package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate

/**
 * What [FileConstraintCheck] evaluates, what it refuses to leave unevaluated, and what one run
 * shares between its constraints.
 *
 * A block that throws, and a backend answering about files it was never handed, are
 * [FileConstraintFailureSpec]'s; the exact report text is [FileConstraintReportSpec]'s. The three are
 * split on size alone — one file covering step 5 would be well past what this repository asks
 * a file to be.
 *
 * Konsist appears nowhere here on purpose: the evaluation, the guard and the report are
 * `:katachi`'s own and have to hold for a `fileConstraint { }` written by hand.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.check` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class FileConstraintCheckSpec : FreeSpec({
    "覆う範囲" - {
        "役割直下の制約が全 layout の和集合を覆う" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("role wide", check = rejectsEverything())
                        layout { "alpha" / "*.kt".file() }
                        layout { "beta" / "*.kt".file() }
                    }
                }
            }

            arch.validate(
                repositoryOf {
                    "alpha" { "A.kt"() }
                    "beta" { "B.kt"() }
                },
                FileConstraintCheck(),
            ).labels() shouldBe listOf(
                "[UnsatisfiedFileConstraint] alpha/A.kt",
                "[UnsatisfiedFileConstraint] beta/B.kt",
            )
        }

        "layout の中に書いた制約はその場所のファイルだけを覆う" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("alpha only", check = rejectsEverything())
                                "*.kt".file()
                            }
                            "beta" / "*.kt".file()
                        }
                    }
                }
            }

            arch.validate(
                repositoryOf {
                    "alpha" { "A.kt"() }
                    "beta" { "B.kt"() }
                },
                FileConstraintCheck(),
            ).labels() shouldBe listOf("[UnsatisfiedFileConstraint] alpha/A.kt")
        }

        "同じファイルを役割直下と layout 内の制約が両方拒んだら2ブロック出る" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("role wide", check = rejectsEverything())
                        layout {
                            "alpha" {
                                fileConstraint("alpha only", check = rejectsEverything())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            val violations = arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())

            violations.labels() shouldBe listOf(
                "[UnsatisfiedFileConstraint] alpha/A.kt",
                "[UnsatisfiedFileConstraint] alpha/A.kt",
            )
            // 役割直下のほうが先。定義の中でも layout { } より上に書かれている。
            violations.unsatisfied().map { it.constraintName } shouldBe
                listOf("role wide", "alpha only")
        }

        "制約をブロックの前に書いても後ろに書いても覆う範囲は変わらない" {
            val before = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("x", check = rejectsEverything())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }
            val after = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                "*.kt".file()
                                fileConstraint("x", check = rejectsEverything())
                            }
                        }
                    }
                }
            }
            val tree = { repositoryOf { "alpha" { "A.kt"(); "B.kt"() } } }

            before.validate(tree(), FileConstraintCheck()).labels() shouldBe
                after.validate(tree(), FileConstraintCheck()).labels()
            before.validate(tree(), FileConstraintCheck()).labels() shouldBe listOf(
                "[UnsatisfiedFileConstraint] alpha/A.kt",
                "[UnsatisfiedFileConstraint] alpha/B.kt",
            )
        }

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
    }
})

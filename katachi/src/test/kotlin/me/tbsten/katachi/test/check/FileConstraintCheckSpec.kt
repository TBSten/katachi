package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.test.check.repositoryOf

/**
 * Which files a [FileConstraintCheck] covers: the union of a Role's layouts, or one layout's files.
 *
 * What each constraint receives as `subject` is [FileConstraintSubjectSpec]'s; a block that throws is
 * [FileConstraintFailureSpec]'s; the exact report text is [FileConstraintReportSpec]'s.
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
    }
})

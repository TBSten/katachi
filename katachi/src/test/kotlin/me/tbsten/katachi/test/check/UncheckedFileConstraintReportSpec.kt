package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraint

/** How UncheckedFileConstraint is reported, and where the report is cut off. */
class UncheckedFileConstraintReportSpec : FreeSpec({
    "UncheckedFileConstraint" - {
        "NotEvaluated のブロックと末尾の件数行" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint(
                                    name = "invoke",
                                    declaredAt = DECLARED_AT,
                                    check = silentCheck(),
                                )
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "A.kt"() } }).report() shouldBe
                """
                Katachi check failed: 1 violation (Failed: 1)

                [UncheckedFileConstraint] alpha
                  Nothing evaluated this constraint, so nothing is known about it.
                  Role: domain.UseCase / FileConstraint: "invoke"
                  Declared at: ProjectArchitecture.kt:61 (layout of alpha)

                  How to fix:
                    - Pass FileConstraintCheck() to assert(): projectArchitecture.assert(FileConstraintCheck())
                    - Remove the constraint at ProjectArchitecture.kt:61 if it is no longer wanted

                1 constraint could not be evaluated.
                """.trimIndent()
        }

        "Failed のブロックは Cause を持ち、How to fix が3行になる" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint(
                                    name = "invoke",
                                    declaredAt = DECLARED_AT,
                                    check = throwing { IllegalStateException("boom") },
                                )
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck()).report() shouldBe
                """
                Katachi check failed: 1 violation (Failed: 1)

                [UncheckedFileConstraint] alpha
                  Katachi failed while evaluating this constraint, so nothing is known about it.
                  Role: domain.UseCase / FileConstraint: "invoke"
                  Declared at: ProjectArchitecture.kt:61 (layout of alpha)
                  Cause: java.lang.IllegalStateException: boom

                  How to fix:
                    - Read the cause above: it says what stopped the constraint
                    - Check the constraint block at ProjectArchitecture.kt:61
                    - If the cause is a KatachiInternalException, report it at https://github.com/TBSten/katachi/issues

                1 constraint could not be evaluated.
                """.trimIndent()
        }
    }

    "打ち切り" - {
        "FileConstraint のブロックが1件は残り、打ち切り行が出る" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint(
                                    name = "no helper",
                                    declaredAt = DECLARED_AT,
                                    check = rejectsEverything(),
                                )
                                "*.kt".file()
                            }
                        }
                    }
                }
            }
            val tree = repositoryOf {
                "alpha" { "Helper.kt"() }
                repeat(12) { index -> "note-$index.md"() }
            }

            val lines = arch.validate(tree, FileConstraintCheck()).report(maxViolations = 2).lines()

            lines.filter { it.startsWith("[") } shouldBe listOf(
                "[UnexpectedFile] note-0.md",
                "[UnsatisfiedFileConstraint] alpha/Helper.kt",
            )
            lines.dropLast(1).last() shouldBe "Showing first 2 (11 more)"
        }
    }
})

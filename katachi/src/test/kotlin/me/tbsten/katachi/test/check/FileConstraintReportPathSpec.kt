package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.files.FsPath

/** Rejects one file, naming what inside it was rejected. */
private fun rejectingDeclaration(file: String, declaration: String?, line: Int?): FileConstraint =
    FileConstraint { subject ->
        subject.files.filter { it == file }.map { FileConstraintFailure(it, declaration, line) }
    }

/** Paths in the file constraint report when the project root is given, and ASCII-only text. */
class FileConstraintReportPathSpec : FreeSpec({
    "プロジェクトルートを渡したとき" - {
        "開きのパスと layout は file URI になり、宣言位置はそのまま" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint(
                                    name = "no helper",
                                    declaredAt = DECLARED_AT,
                                    check = rejectingDeclaration("alpha/Helper.kt", "Helper", 12),
                                )
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "Helper.kt"() } }, FileConstraintCheck())
                .report(projectRoot = FsPath.of("/repo")) shouldBe
                """
                Katachi check failed: 1 violation (FileConstraint: 1)

                [UnsatisfiedFileConstraint] file:///repo/alpha/Helper.kt
                  Role: domain.UseCase / FileConstraint: "no helper"
                  Declaration: Helper (line 12)
                  Declared at: ProjectArchitecture.kt:61 (layout of file:///repo/alpha)
                """.trimIndent()
        }

        "パスを持たない制約の開きは宣言したファイル名のままにする" {
            // `reportPath`'s last fallback. The DSL refuses a constraint on a role without a
            // layout, so the violation is built from one it does produce.
            val declared = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint(name = "invoke", declaredAt = DECLARED_AT, check = silentCheck())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }.validate(repositoryOf { "alpha" { "A.kt"() } }).filterIsInstance<UncheckedFileConstraint>().single()
            val fallback = UncheckedFileConstraint(
                path = DECLARED_AT.fileName,
                reason = UncheckedFileConstraintReason.NotEvaluated,
                role = declared.role,
                constraintName = declared.constraintName,
                layoutPath = null,
                declaredAt = DECLARED_AT,
                cause = null,
            )

            listOf(fallback).report(projectRoot = FsPath.of("/repo")).lines()[2] shouldBe
                "[UncheckedFileConstraint] ProjectArchitecture.kt"
        }
    }

    "ASCII のみ" - {
        "katachi が書く文面に非 ASCII が混ざらない" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        fileConstraint(
                            name = "role wide",
                            declaredAt = DECLARED_AT,
                            check = throwing { IllegalStateException("boom") },
                        )
                        layout {
                            "alpha" {
                                fileConstraint(
                                    name = "alpha only",
                                    declaredAt = DECLARED_AT,
                                    check = rejectsEverything(),
                                )
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            val report = arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck()).report()

            report.filterNot { it.code < 128 } shouldBe ""
        }
    }
})

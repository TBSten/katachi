package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.gradle.gradle

/** Rejects one file, naming what inside it was rejected. */
private fun rejectingDeclaration(file: String, declaration: String?, line: Int?): FileConstraint =
    FileConstraint { subject ->
        subject.files.filter { it == file }.map { FileConstraintFailure(it, declaration, line) }
    }

class FileConstraintReportSpec : FreeSpec({
    "UnsatisfiedFileConstraint" - {
        "名前・宣言・行・layout をすべて持つブロック" {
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
                .report() shouldBe
                """
                Katachi check failed: 1 violation (FileConstraint: 1)

                [UnsatisfiedFileConstraint] alpha/Helper.kt
                  Role: domain.UseCase / FileConstraint: "no helper"
                  Declaration: Helper (line 12)
                  Declared at: ProjectArchitecture.kt:61 (layout of alpha)
                """.trimIndent()
        }

        "名前も宣言も layout も無いブロックは既定の名前と Declared at だけを出す" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        fileConstraint(
                            declaredAt = DECLARED_AT,
                            check = rejectingDeclaration("alpha/Helper.kt", null, null),
                        )
                        layout { "alpha" / "*.kt".file() }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "Helper.kt"() } }, FileConstraintCheck())
                .report() shouldBe
                """
                Katachi check failed: 1 violation (FileConstraint: 1)

                [UnsatisfiedFileConstraint] alpha/Helper.kt
                  Role: domain.UseCase / FileConstraint: "fileConstraint"
                  Declared at: ProjectArchitecture.kt:61
                """.trimIndent()
        }

        "hook の制約の違反は Role に Gradle.BuildScript、Declared at に hook の中の行を持つ" {
            // The one block here whose site is captured rather than passed: what it pins is that
            // the site is the user's line inside the hook, not katachi's `gradle()` or the call to it.
            val line = Throwable().stackTrace.first().lineNumber + 4
            val arch = architectureOf {
                gradle(requireWrapper = false) {
                    buildScript {
                        fileConstraint("no app script", check = rejectingDeclaration("app/build.gradle.kts", null, null))
                    }
                }
            }

            arch.validate(repositoryOf { "build.gradle.kts"(); "app" { "build.gradle.kts"() } }, FileConstraintCheck())
                .report() shouldBe
                """
                Katachi check failed: 1 violation (FileConstraint: 1)

                [UnsatisfiedFileConstraint] app/build.gradle.kts
                  Role: Gradle.BuildScript / FileConstraint: "no app script"
                  Declared at: FileConstraintReportSpec.kt:$line
                """.trimIndent()
        }

        "行が分からないときは宣言名だけを出す" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint(
                                    name = "no helper",
                                    declaredAt = DECLARED_AT,
                                    check = rejectingDeclaration("alpha/Helper.kt", "Helper", null),
                                )
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "Helper.kt"() } }, FileConstraintCheck())
                .report().lines()[4] shouldBe "  Declaration: Helper"
        }

        "How to fix は出さない" {
            // 制約の中身は任意の Kotlin 式なので、何を満たせばよいかを katachi は知らない。
            // 推測を書いた瞬間、それは katachi が作った嘘になる。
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

            arch.validate(repositoryOf { "alpha" { "Helper.kt"() } }, FileConstraintCheck())
                .report() shouldNotContain "How to fix:"
        }
    }
})

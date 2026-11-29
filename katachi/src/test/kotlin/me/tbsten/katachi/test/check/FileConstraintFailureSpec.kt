package me.tbsten.katachi.test.check

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.check.KatachiFileConstraintSubjectException
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraint

class FileConstraintFailureSpec : FreeSpec({
    "ブロックが投げる" - {
        "reason=Failed になり、原因がそのまま乗る" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("invoke", check = throwing { IllegalStateException("boom") })
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            val unchecked = arch
                .validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())
                .unchecked()
                .single()

            unchecked.reason shouldBe UncheckedFileConstraintReason.Failed
            unchecked.constraintName shouldBe "invoke"
            unchecked.layoutPath shouldBe "alpha"
            unchecked.cause.shouldBeInstanceOf<IllegalStateException>().message shouldBe "boom"
        }

        "1つ目が落ちても残りの制約は評価される" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("first", check = throwing { IllegalStateException("boom") })
                                fileConstraint("second", check = rejectsEverything())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            val violations = arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())

            violations.labels() shouldBe listOf(
                "[UnsatisfiedFileConstraint] alpha/A.kt",
                "[UncheckedFileConstraint] alpha",
            )
            violations.unsatisfied().single().constraintName shouldBe "second"
            violations.unchecked().single().constraintName shouldBe "first"
        }

        "役割直下の制約が落ちても1行目がドットにならない" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("role wide", check = throwing { IllegalStateException("boom") })
                        layout { "alpha" / "*.kt".file() }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())
                .unchecked().single().path shouldBe "alpha"
        }

        "握ってはいけない4種は素通りする" {
            val fatals = listOf<() -> Throwable>(
                { StackOverflowError() },
                { InterruptedException("stop") },
                { AssertionError("this is a result, not a failure") },
                { NoClassDefFoundError("SomeClass") },
            )

            for (fatal in fatals) {
                val arch = architectureOf {
                    "domain".group {
                        "UseCase".role {
                            layout { "alpha" { fileConstraint("fatal", check = throwing(fatal)); "*.kt".file() } }
                        }
                    }
                }

                val thrown = shouldThrow<Throwable> {
                    arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())
                }
                thrown::class shouldBe fatal()::class
            }
        }
    }

    "subject の外を答える" - {
        "答え全体が退けられ、reason=Failed になる" {
            val outsider = FileConstraint { subject ->
                subject.files.map { FileConstraintFailure(it) } + FileConstraintFailure("build.gradle.kts")
            }
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout { "alpha" { fileConstraint("no outsiders", check = outsider); "*.kt".file() } }
                    }
                }
            }

            val violations = arch.validate(
                repositoryOf {
                    "alpha" { "A.kt"() }
                    "build.gradle.kts"()
                },
                FileConstraintCheck(),
            )

            // 覆っていたファイルの違反も残らない。1 つでも外を答えたバックエンドは、
            // 自分が正しいファイルを見ているという根拠を失っている。
            violations.unsatisfied().shouldBeEmpty()
            val unchecked = violations.unchecked().single()
            unchecked.reason shouldBe UncheckedFileConstraintReason.Failed
            val cause = unchecked.cause.shouldBeInstanceOf<KatachiFileConstraintSubjectException>()
            cause.outside shouldBe listOf("build.gradle.kts")
            cause.role shouldBe "domain.UseCase"
            cause.constraintName shouldBe "no outsiders"
        }

        "何件落としたかがレポートの Cause 行に出る" {
            val outsider = FileConstraint {
                listOf("a.kt", "b.kt", "c.kt", "d.kt").map { FileConstraintFailure(it) }
            }
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout { "alpha" { fileConstraint("no outsiders", check = outsider); "*.kt".file() } }
                    }
                }
            }

            val violations = arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())

            violations.unchecked().single().cause
                .shouldBeInstanceOf<KatachiFileConstraintSubjectException>()
                .outside shouldBe listOf("a.kt", "b.kt", "c.kt", "d.kt")
            // 件数が先、名前は3件まで。残りは "..." に畳まれるが、件数は畳まれない。
            violations.report() shouldContain
                "Cause: me.tbsten.katachi.check.KatachiFileConstraintSubjectException: " +
                "File constraint \"no outsiders\" of role \"domain.UseCase\" answered about 4 files " +
                "it was not asked about: file:///repo/a.kt, file:///repo/b.kt, file:///repo/c.kt, ..."
        }
    }
})

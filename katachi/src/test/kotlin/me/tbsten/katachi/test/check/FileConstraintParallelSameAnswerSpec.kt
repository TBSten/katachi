package me.tbsten.katachi.test.check

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.processor.internal.process
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Everything a spec compares about a violation, since violations compare by identity. */
private fun List<Violation>.described(): List<String> = map { violation ->
    when (violation) {
        is UnsatisfiedFileConstraint -> "unsatisfied ${violation.constraintName} ${violation.path}"
        is UncheckedFileConstraint -> "unchecked ${violation.constraintName} ${violation.reason}"
        else -> "${violation.label} ${violation.path}"
    }
}

/** Running file constraints in parallel gives the same answer. */
class FileConstraintParallelSameAnswerSpec : FreeSpec({
    "並列にしても答えは変わらない" - {
        "違反の中身と並び順が逐次と同じ" {
            val arch = manyConstraints()
            val tree = repositoryOf {
                "alpha" { "A.kt"(); "B.kt"(); "C.kt"() }
                "beta" { "D.kt"(); "E.kt"() }
                "gamma" { "F.kt"(); "G.kt"() }
            }

            val serial = arch.validate(tree, FileConstraintCheck())
            val parallel = arch.validate(tree, FileConstraintCheck(parallelism = 4))

            serial.size shouldBe 15
            parallel.described() shouldBe serial.described()
        }

        "先に宣言した制約が後で終わっても、宣言順で返す" {
            val lastDone = CountDownLatch(1)
            val first = FileConstraint { subject ->
                // Only finishes once the last one has, so completion order is the reverse of
                // declaration order.
                lastDone.await(10, TimeUnit.SECONDS) shouldBe true
                subject.files.map { FileConstraintFailure(it) }
            }
            val last = FileConstraint { subject ->
                subject.files.map { FileConstraintFailure(it) }.also { lastDone.countDown() }
            }
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("first", check = first)
                                fileConstraint("last", check = last)
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            val violations = arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck(parallelism = 2))

            violations.unsatisfied().map { it.constraintName } shouldBe listOf("first", "last")
        }

        "投げた制約だけが Unchecked(Failed) になり、ほかは答える" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("broken", check = throwing { IllegalStateException("boom") })
                                fileConstraint("fine", check = rejectsEverything())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }
            val tree = repositoryOf { "alpha" { "A.kt"() } }

            val parallel = arch.validate(tree, FileConstraintCheck(parallelism = 2))

            parallel.described() shouldBe arch.validate(tree, FileConstraintCheck()).described()
            val unchecked = parallel.unchecked().single()
            unchecked.constraintName shouldBe "broken"
            unchecked.reason shouldBe UncheckedFileConstraintReason.Failed
            parallel.unsatisfied().map { it.constraintName } shouldBe listOf("fine")
        }

        "制約が投げた AssertionError は逐次と同じく failure として返す" {
            val assertion = AssertionError("the caller's own answer")
            val arch = twoConstraints(throwing { assertion }, silentCheck())

            val result = shouldNotThrowAny {
                arch.process(FileConstraintCheck(parallelism = 2), repositoryOf { "alpha" { "A.kt"() } })
            }

            result.exceptionOrNull() shouldBeSameInstanceAs assertion
        }

        "致命的な例外は逐次と同じく投げる" {
            val arch = twoConstraints(silentCheck(), throwing { StackOverflowError() })

            shouldThrow<StackOverflowError> {
                arch.process(FileConstraintCheck(parallelism = 2), repositoryOf { "alpha" { "A.kt"() } })
            }
        }
    }
})

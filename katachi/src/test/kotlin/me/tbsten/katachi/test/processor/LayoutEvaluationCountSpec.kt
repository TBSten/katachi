package me.tbsten.katachi.test.processor

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.LayoutCheck
import me.tbsten.katachi.check.internal.assertNoErrors
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.repositoryOf

/**
 * How many times one run evaluates each role's `layout { }` block.
 *
 * `declaredEntries` (the definition read without the project) and the walk (the definition
 * read against the project) used to evaluate every block once each. Nothing a role writes
 * reads the project any more, so every role is evaluated once and both readings share that one
 * result. What must not change is what either reading answers.
 */
class LayoutEvaluationCountSpec : FreeSpec({
    "layout ブロックを評価する回数" - {
        "LayoutCheck を1回走らせると、役割の layout ブロックは1回だけ評価される" {
            var evaluations = 0
            val definition = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            evaluations++
                            "useCase" / "*UseCase".ktFile()
                        }
                    }
                }
            }
            val tree = repositoryOf { "useCase" { "GetUserUseCase.kt"() } }

            definition.process(LayoutCheck(), tree).getOrThrow() shouldBe emptyList()

            evaluations shouldBe 1
        }

        "assert 系の入口でも1回だけ評価される" {
            var evaluations = 0
            val definition = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            evaluations++
                            "useCase" / "*UseCase".ktFile()
                        }
                    }
                }
            }

            definition.assertNoErrors(repositoryOf { "useCase" { "GetUserUseCase.kt"() } }) shouldBe emptyList()

            evaluations shouldBe 1
        }

        "declaredEntries を走査より先に読んでも1回だけ評価される" {
            var evaluations = 0
            val definition = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            evaluations++
                            "useCase" / "*UseCase".ktFile()
                        }
                    }
                }
            }
            val tree = repositoryOf { "useCase" { "GetUserUseCase.kt"() } }

            definition.process(tree) { context ->
                context.declaredEntries
                context.filesOf(context.roles.single())
            } shouldBe listOf("useCase/GetUserUseCase.kt")

            evaluations shouldBe 1
        }

        "ワイルドカードのディレクトリを書いた役割も、書いていない役割も1回" {
            // A wildcard directory is one answer -- the pattern as written -- for both readings,
            // so no role is evaluated twice.
            var wildcardEvaluations = 0
            var plainEvaluations = 0
            val definition = architectureOf {
                "feature".group {
                    "Module".role {
                        layout {
                            wildcardEvaluations++
                            "feature/*" { }
                        }
                    }
                }
                "core".group {
                    "Data".role {
                        layout {
                            plainEvaluations++
                            "core/data" { }
                        }
                    }
                }
            }
            val tree = repositoryOf {
                "feature" { "home" { } }
                "core" { "data" { } }
            }

            definition.process(LayoutCheck(), tree).getOrThrow() shouldBe emptyList()

            wildcardEvaluations shouldBe 1
            plainEvaluations shouldBe 1
        }
    }
})

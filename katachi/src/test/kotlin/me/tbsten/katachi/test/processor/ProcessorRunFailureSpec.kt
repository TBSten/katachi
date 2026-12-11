package me.tbsten.katachi.test.processor

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.processor.internal.runProcessors
import me.tbsten.katachi.template.GenerateCodeFromTemplate
import me.tbsten.katachi.test.check.architectureOf

/** Exceptions thrown while preparing a run, and inside a template, come out as [FAILED] and not as a raw stack trace. */
class ProcessorRunFailureSpec : FreeSpec({
    val definition = architectureOf {
        "domain".group { "UseCase".role { layout { "useCase" / "*UseCase".ktFile() } } }
    }

    "runProcessors の失敗" - {
        "undeclaredArgNames で投げた processor は [FAILED] の整形で出て、残りは走らせずに理由を出す" {
            val lines = mutableListOf<String>()

            val summary = runProcessors(
                architecture = definition,
                registry = mapOf("a" to ObjectProcessor::class.java, "broken" to UndeclaredNamesBoomProcessor::class.java),
                processorKeys = listOf("a", "broken"),
                rawArgs = emptyMap(),
                out = lines::add,
            )

            summary.succeeded shouldBe 0
            summary.failed shouldBe 2
            lines shouldContain "[FAILED] broken"
            lines shouldContain "  undeclared names boom"
            lines shouldContain "[FAILED] a"
            lines.single { it.startsWith("  Processor \"a\" was not run") } shouldContain "broken failed before any processor ran"
        }

        "テンプレートの引数の検査で投げた例外（capture とパラメータの衝突）も生のスタックトレースにせず [FAILED] template で出す" {
            // "name" is both a directory-level capture and the template's own parameter --
            // both would read --arg name=..., which is exactly what KatachiTemplateParameterConflictException refuses.
            val withConflict = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "useCase" / "${capture("name")}UseCase.kt".file().template {
                                val name by stringParameter()
                                "class ${name}UseCase"
                            }
                        }
                    }
                }
            }
            val lines = mutableListOf<String>()

            val summary = runProcessors(
                architecture = withConflict,
                registry = mapOf("template" to GenerateCodeFromTemplate::class.java),
                processorKeys = listOf("template"),
                rawArgs = mapOf("template" to "UseCase", "name" to "User"),
                out = lines::add,
            )

            summary.succeeded shouldBe 0
            summary.failed shouldBe 1
            lines shouldContain "[FAILED] template"
            withClue(lines.joinToString("\n")) {
                lines.any { it.contains("is also the name of") } shouldBe true
            }
        }

        "テンプレートの中で投げた例外も [FAILED] template で出す" {
            val withThrowingTemplate = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "useCase" / "GetUserUseCase.kt".file().template {
                                error("boom")
                            }
                        }
                    }
                }
            }
            val lines = mutableListOf<String>()

            val summary = runProcessors(
                architecture = withThrowingTemplate,
                registry = mapOf("template" to GenerateCodeFromTemplate::class.java),
                processorKeys = listOf("template"),
                rawArgs = mapOf("template" to "UseCase"),
                out = lines::add,
            )

            summary.succeeded shouldBe 0
            summary.failed shouldBe 1
            lines shouldContain "[FAILED] template"
            lines shouldContain "  boom"
        }
    }
})

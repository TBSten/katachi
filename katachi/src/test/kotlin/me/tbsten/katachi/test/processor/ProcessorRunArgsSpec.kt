package me.tbsten.katachi.test.processor

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.processor.KatachiUnknownProcessorArgException
import me.tbsten.katachi.processor.internal.runProcessors
import me.tbsten.katachi.test.check.architectureOf

/** How `runProcessors` judges and hands out `--arg`s across the processors it runs. */
class ProcessorRunArgsSpec : FreeSpec({
    val definition = architectureOf {
        "domain".group { "UseCase".role { layout { "useCase" / "*UseCase".ktFile() } } }
    }

    "runProcessors の --arg" - {
        "未知の --arg は選ばれた processor 全部の和集合に対して1回だけ判定される" {
            // Unit を args に取る processor と roleName を知っている processor を同時に指定して
            // roleName を渡しても通る。
            runProcessors(
                architecture = definition,
                registry = mapOf(
                    "noArg" to ObjectProcessor::class.java,
                    "roleName" to RunRoleNameProcessor::class.java,
                ),
                processorKeys = listOf("noArg", "roleName"),
                rawArgs = mapOf("roleName" to "GetUser"),
                out = {},
            )
        }

        "どの processor も知らない --arg キーは、スタックトレースにせず [FAILED] で出して何も走らせない" {
            val lines = mutableListOf<String>()

            val summary = runProcessors(
                architecture = definition,
                registry = mapOf("noArg" to ObjectProcessor::class.java),
                processorKeys = listOf("noArg"),
                rawArgs = mapOf("typo" to "x"),
                out = { lines += it },
            )

            summary.failed shouldBe 1
            summary.failures.single().cause.shouldBeInstanceOf<KatachiUnknownProcessorArgException>()
            lines.any { it == "[FAILED] noArg" } shouldBe true
            lines.any { it.contains("Unknown processor argument(s): typo") } shouldBe true
        }

        "選ばれた processor の undeclaredArgNames は、表明なしに known へ足される" {
            // build.gradle.kts -> 生成コード -> KatachiEntryPoint -> ここ、の最後の繋ぎ目。
            // 表明の仕組みが無くなったので、選ばれてさえいれば常に問い合わせる。
            val summary = runProcessors(
                architecture = definition,
                registry = mapOf("undeclared" to UndeclaredNameRunProcessor::class.java),
                processorKeys = listOf("undeclared"),
                rawArgs = mapOf("greeting" to "hi"),
                out = {},
            )

            summary.failed shouldBe 0
        }

        "argsFor" - {
            val registry = mapOf(
                "a" to RecordingProcessorA::class.java,
                "b" to RecordingProcessorB::class.java,
            )

            "argsFor の引数はその processor にだけ届き、他の processor は既定値のまま" {
                val summary = runProcessors(
                    architecture = definition,
                    registry = registry,
                    processorKeys = listOf("a", "b"),
                    rawArgs = emptyMap(),
                    argsFor = mapOf("a" to mapOf("roleName" to "OnlyA")),
                    out = {},
                )

                summary.failed shouldBe 0
                RecordingProcessorA.seen shouldBe Seen("OnlyA", mapOf("roleName" to "OnlyA"))
                RecordingProcessorB.seen shouldBe Seen("", emptyMap())
            }

            "同じ名前なら --arg（rawArgs）が argsFor に勝つ" {
                runProcessors(
                    architecture = definition,
                    registry = registry,
                    processorKeys = listOf("a", "b"),
                    rawArgs = mapOf("roleName" to "FromCommandLine"),
                    argsFor = mapOf("a" to mapOf("roleName" to "FromBuildScript")),
                    out = {},
                )

                RecordingProcessorA.seen shouldBe Seen("FromCommandLine", mapOf("roleName" to "FromCommandLine"))
                RecordingProcessorB.seen shouldBe Seen("FromCommandLine", mapOf("roleName" to "FromCommandLine"))
            }

            "argsFor の名前はその processor だけで判定され、他の processor が知っていても落ちる" {
                RanFlag.ran = false

                val summary = runProcessors(
                    architecture = definition,
                    registry = mapOf(
                        "first" to RecordsRunProcessor::class.java,
                        "roleName" to RunRoleNameProcessor::class.java,
                    ),
                    processorKeys = listOf("first", "roleName"),
                    rawArgs = emptyMap(),
                    argsFor = mapOf("first" to mapOf("roleName" to "X")),
                    out = {},
                )

                val thrown = summary.failures.first().cause as KatachiUnknownProcessorArgException
                thrown.unknown shouldBe setOf("roleName")
                withClue("判定はどの processor も走る前に終わっている") { RanFlag.ran shouldBe false }
            }

            "argsFor があっても走査は1回で済む" {
                fun listCallsFor(argsFor: Map<String, Map<String, String>>): Int {
                    val tree = RunCountingFileSystem(fakeFileSystemFor())
                    runProcessors(
                        architecture = definition,
                        registry = mapOf(
                            "a" to FilesReadingProcessorA::class.java,
                            "b" to FilesReadingProcessorB::class.java,
                        ),
                        processorKeys = listOf("a", "b"),
                        rawArgs = emptyMap(),
                        argsFor = argsFor,
                        fileSystem = tree,
                        out = {},
                    )
                    return tree.listCalls
                }

                listCallsFor(mapOf("a" to emptyMap())) shouldBe listCallsFor(emptyMap())
            }
        }
    }
})

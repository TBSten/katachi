package me.tbsten.katachi.test.processor

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.processor.KatachiProcessorNotFoundException
import me.tbsten.katachi.processor.KatachiProcessorNotInstantiableException
import me.tbsten.katachi.processor.KatachiProcessorTypeException
import me.tbsten.katachi.processor.internal.instantiateProcessor
import me.tbsten.katachi.processor.internal.runProcessors
import me.tbsten.katachi.test.check.architectureOf

/** Which processors `runProcessors` instantiates and runs, in what order, and over how many walks. */
class ProcessorRunSpec : FreeSpec({
    val definition = architectureOf {
        "domain".group { "UseCase".role { layout { "useCase" / "*UseCase".ktFile() } } }
    }

    "instantiateProcessor" - {
        "object の processor は INSTANCE 経由で実体化できる" {
            instantiateProcessor(ObjectProcessor::class.java) shouldBe ObjectProcessor
        }

        "引数なし class の processor はコンストラクタ経由で実体化できる" {
            instantiateProcessor(NoArgClassProcessor::class.java).shouldBeInstanceOfNoArgClassProcessor()
        }

        "引数ありコンストラクタしか無い class は INSTANCE と引数なしコンストラクタの両方を探したと言って落ちる" {
            val thrown = shouldThrow<KatachiProcessorNotInstantiableException> {
                instantiateProcessor(RequiresArgumentProcessor::class.java)
            }

            thrown.type shouldBe RequiresArgumentProcessor::class.java
            thrown.message.shouldNotBeNull() shouldContain "INSTANCE"
            thrown.message.shouldNotBeNull() shouldContain "no-argument constructor"
        }

        "ArchitectureProcessor でないクラスは KatachiProcessorTypeException になる" {
            val thrown = shouldThrow<KatachiProcessorTypeException> {
                instantiateProcessor(NotAProcessor::class.java)
            }

            thrown.type shouldBe NotAProcessor::class.java
        }
    }

    "runProcessors" - {
        "未登録キーは登録済みキーの一覧つきで落ちる" {
            val thrown = shouldThrow<KatachiProcessorNotFoundException> {
                runProcessors(
                    architecture = definition,
                    registry = mapOf("known" to ObjectProcessor::class.java),
                    processorKeys = listOf("unknown"),
                    rawArgs = emptyMap(),
                    out = {},
                )
            }

            thrown.key shouldBe "unknown"
            thrown.known shouldContain "known"
        }

        "2つ指定すると1回の実行で両方走り、サマリに両方の成功が出る" {
            val lines = mutableListOf<String>()

            val summary = runProcessors(
                architecture = definition,
                registry = mapOf("a" to ObjectProcessor::class.java, "b" to NoArgClassProcessor::class.java),
                processorKeys = listOf("a", "b"),
                rawArgs = emptyMap(),
                out = lines::add,
            )

            summary.succeeded shouldBe 2
            summary.failed shouldBe 0
            lines.joinToString("\n") shouldContain "2 succeeded, 0 failed"
        }

        "片方が例外を投げても、もう片方は走り、サマリが 1 succeeded, 1 failed になる" {
            val summary = runProcessors(
                architecture = definition,
                registry = mapOf("ok" to ObjectProcessor::class.java, "boom" to BoomProcessor::class.java),
                processorKeys = listOf("ok", "boom"),
                rawArgs = emptyMap(),
                out = {},
            )

            summary.succeeded shouldBe 1
            summary.failed shouldBe 1
        }

        "実体化や未知キー判定は、どの processor も走る前に終わっている" {
            RanFlag.ran = false

            shouldThrow<KatachiProcessorNotFoundException> {
                runProcessors(
                    architecture = definition,
                    registry = mapOf("first" to RecordsRunProcessor::class.java),
                    processorKeys = listOf("first", "missing"),
                    rawArgs = emptyMap(),
                    out = {},
                )
            }

            RanFlag.ran shouldBe false
        }

        "走査は1回で済む -- 2 processor でも1 processor と同じだけしか list が呼ばれない" {
            fun listCallsFor(keys: List<String>): Int {
                val tree = RunCountingFileSystem(fakeFileSystemFor())
                runProcessors(
                    architecture = definition,
                    registry = mapOf(
                        "a" to FilesReadingProcessorA::class.java,
                        "b" to FilesReadingProcessorB::class.java,
                    ),
                    processorKeys = keys,
                    rawArgs = emptyMap(),
                    fileSystem = tree,
                    out = {},
                )
                return tree.listCalls
            }

            listCallsFor(listOf("a", "b")) shouldBe listCallsFor(listOf("a"))
        }
    }
})

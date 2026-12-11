package me.tbsten.katachi.test.processor

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.processor.internal.runProcessors
import me.tbsten.katachi.test.check.architectureOf

/** What `runProcessors` prints for each processor: [OK] with its result, [FAILED] with its message, and the summary. */
class ProcessorRunOutputSpec : FreeSpec({
    val definition = architectureOf {
        "domain".group { "UseCase".role { layout { "useCase" / "*UseCase".ktFile() } } }
    }

    "runProcessors の出力" - {
        "出力フォーマットが設計の見本どおりになる" {
            val lines = mutableListOf<String>()

            runProcessors(
                architecture = definition,
                registry = mapOf("logging" to RunLoggingProcessor::class.java, "boom" to BoomProcessor::class.java),
                processorKeys = listOf("logging", "boom"),
                rawArgs = emptyMap(),
                out = lines::add,
            )

            val text = lines.joinToString("\n")
            text shouldContain "[1/3] Processors: logging, boom"
            text shouldContain "[2/3] Processing..."
            text shouldContain "  [logging] hello"
            text shouldContain "=".repeat(40)
            text shouldContain "[3/3] Katachi processor run: 1 succeeded, 1 failed"
            text shouldContain "[OK] logging"
            text shouldContain "[FAILED] boom"
            text shouldContain "  boom message"
            text.shouldNotContain("|")
        }

        "failure を返した processor は [FAILED] とメッセージの全行を出し、失敗に数えられる" {
            val lines = mutableListOf<String>()

            val summary = runProcessors(
                architecture = definition,
                registry = mapOf("ok" to ObjectProcessor::class.java, "no" to AnswersNoProcessor::class.java),
                processorKeys = listOf("ok", "no"),
                rawArgs = emptyMap(),
                out = lines::add,
            )

            summary.succeeded shouldBe 1
            summary.failed shouldBe 1
            val failedAt = lines.indexOf("[FAILED] no")
            withClue("複数行のメッセージも、1行目だけでなく全行が processor の下に字下げされて並ぶ") {
                lines.subList(failedAt + 1, failedAt + 3) shouldBe
                    listOf("  2 roles are still named Todo.", "  Rename them before the release.")
            }
        }

        "投げた processor も [FAILED] とメッセージを出し、失敗に数えられる" {
            val lines = mutableListOf<String>()

            val summary = runProcessors(
                architecture = definition,
                registry = mapOf("boom" to BoomProcessor::class.java),
                processorKeys = listOf("boom"),
                rawArgs = emptyMap(),
                out = lines::add,
            )

            summary.failed shouldBe 1
            val failedAt = lines.indexOf("[FAILED] boom")
            lines[failedAt + 1] shouldBe "  boom message"
        }

        "success の Collection は1要素1行で [OK] の下に出る" {
            val lines = mutableListOf<String>()

            runProcessors(
                architecture = definition,
                registry = mapOf("names" to NamesProcessor::class.java),
                processorKeys = listOf("names"),
                rawArgs = emptyMap(),
                out = lines::add,
            )

            val okAt = lines.indexOf("[OK] names")
            lines.subList(okAt + 1, okAt + 3) shouldBe listOf("first", "second")
        }

        "success の Violation は [label] と file URI の1行で出る" {
            val lines = mutableListOf<String>()

            runProcessors(
                architecture = definition,
                registry = mapOf("found" to FoundProcessor::class.java),
                processorKeys = listOf("found"),
                rawArgs = emptyMap(),
                fileSystem = fakeFileSystemFor(),
                out = lines::add,
            )

            val okAt = lines.indexOf("[OK] found")
            lines[okAt + 1] shouldBe "[FoundIt] file:///repo/app/src/Foo.kt"
        }

        "Unit を返す processor は結果を印字せず、非 Unit は印字する" {
            val lines = mutableListOf<String>()

            runProcessors(
                architecture = definition,
                registry = mapOf(
                    "unit" to ObjectProcessor::class.java,
                    "value" to ValueProcessor::class.java,
                ),
                processorKeys = listOf("unit", "value"),
                rawArgs = emptyMap(),
                out = lines::add,
            )

            lines shouldContain "42"
        }
    }
})

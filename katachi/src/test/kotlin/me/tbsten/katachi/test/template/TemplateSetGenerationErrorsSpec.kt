package me.tbsten.katachi.test.template

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import java.util.concurrent.Executors
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.processor.internal.RealArchitectureProcessContext
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.template.GenerateCodeFromTemplate
import me.tbsten.katachi.template.KatachiInvalidTemplateCaptureValueException
import me.tbsten.katachi.template.KatachiInvalidTemplateSetArgException
import me.tbsten.katachi.template.KatachiInvalidTemplateSetArgException.Problem
import me.tbsten.katachi.dsl.template

/** Invalid member values, the generation log, and generating from several threads. */
class TemplateSetGenerationErrorsSpec : FreeSpec({
    "メンバの capture の値が 1 階層として不正なら、組の例外ではなく capture の例外がそのまま出る" {
        val arch = templateSetArchitecture {
            val name by stringParameter()
            template("feature.FeatureScreen") { arg("name", name) }
        }

        val thrown = shouldThrow<KatachiInvalidTemplateCaptureValueException> {
            arch.generated(set, mapOf("name" to "a/b"))
        }

        thrown::class shouldBe KatachiInvalidTemplateCaptureValueException::class
    }

    "メンバの Boolean が読めない値なら、渡した値と受け付ける綴りと直す場所が文面に出る" {
        val arch = templateSetArchitecture {
            val name by stringParameter()
            template("feature.FeatureViewModel") { arg("name", name); arg("withState", "maybe") }
        }

        val thrown = shouldThrow<KatachiInvalidTemplateSetArgException> {
            arch.generated(set, mapOf("name" to "Home"))
        }

        thrown.problem shouldBe Problem.InvalidValue
        thrown.values shouldBe mapOf("withState" to "maybe")
        thrown.message!! shouldContain "withState=\"maybe\""
        thrown.message!! shouldContain "withState takes true or false"
        thrown.message!! shouldContain "Change arg(\"withState\", ...) in template(\"feature.FeatureViewModel\") at"
    }

    "読めない値と不足が同時なら、InvalidValue の文面に不足の分の Add arg も出る" {
        val both = templateSetArchitecture {
            // 読めない値 (withState) と不足 (capture の name) を同時に起こす。
            template("feature.FeatureViewModel") { arg("withState", "maybe") }
        }

        val thrown = shouldThrow<KatachiInvalidTemplateSetArgException> { both.generated(set) }

        thrown.problem shouldBe Problem.InvalidValue
        thrown.message!! shouldContain "Add arg(\"name\", ...) to template(\"feature.FeatureViewModel\")"
    }

    "生成のログは組の指定と対象の URI を書く" {
        val arch = templateSetArchitecture {
            template("feature.FeatureScreen") { arg("name", "Home") }
            template("feature.FeatureViewModel") { arg("name", "Home") }
        }
        withTempProject { dir ->
            val logs = mutableListOf<String>()
            val context = RealArchitectureProcessContext(
                architecture = arch,
                args = GenerateCodeFromTemplate.Args(template = listOf(set)),
                fileSystem = RealFileSystem(dir),
                onLog = { logs += it },
            )

            GenerateCodeFromTemplate.process(context).getOrThrow()

            logs.first() shouldStartWith "Generating 2 files of template set feature.NewFeature under file://"
        }
    }

    "同じ Architecture で複数のスレッドが違う値で同時に生成しても、それぞれの値の結果になる" {
        val arch = templateSetArchitecture {
            val name by stringParameter()
            template("feature.FeatureScreen") { arg("name", name) }
        }
        val pool = Executors.newFixedThreadPool(8)
        try {
            val results = (1..64).map { index ->
                index to pool.submit<Map<String, String>> { arch.generated(set, mapOf("name" to "N$index")) }
            }
            results.forEach { (index, future) ->
                future.get() shouldContainExactly mapOf("feature/N${index}Screen.kt" to "screen N$index")
            }
        } finally {
            pool.shutdownNow()
        }
    }
})

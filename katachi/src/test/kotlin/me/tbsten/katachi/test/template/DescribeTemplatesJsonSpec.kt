package me.tbsten.katachi.test.template

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.pascalCase
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.ide.internal.DescribeTemplatesJson
import me.tbsten.katachi.ide.internal.KatachiTemplatesJsonIoException
import me.tbsten.katachi.processor.process
import me.tbsten.katachi.test.check.architectureOf

/** `DescribeTemplatesJson`, end to end: writes `output`, still prints the list. */
class DescribeTemplatesJsonSpec : FreeSpec({
    val arch = architectureOf {
        "domain".group {
            "UseCase".role {
                layout {
                    "useCase" / "${capture("name")}UseCase.kt".file().template {
                        "class ${captureValue("name")}UseCase"
                    }
                }
            }
        }
    }

    "output に書く" {
        withTempProject { projectDir ->
            val output = projectDir.resolve("templateDescription.json")

            arch.process(
                DescribeTemplatesJson,
                DescribeTemplatesJson.Args(output = output.path),
            ).getOrThrow()

            output.exists() shouldBe true
            output.readText() shouldContain "\"template\": \"domain.UseCase\""
        }
    }

    "書けない先は KatachiTemplatesJsonIoException の failure で、例外は外に出ない" {
        withTempProject { projectDir ->
            val directory = projectDir.resolve("taken").apply { mkdirs() }

            val failure = arch.process(DescribeTemplatesJson, DescribeTemplatesJson.Args(output = directory.path)).exceptionOrNull()

            (failure is KatachiTemplatesJsonIoException) shouldBe true
            failure?.message.orEmpty() shouldContain "Cannot write the template JSON"
        }
    }

    "JSON にはテンプレート単位の template / id / conflict / pattern / segment があり、fileCount / unresolvedPatterns は無い" {
        withTempProject { projectDir ->
            val output = projectDir.resolve("templateDescription.json")
            arch.process(
                DescribeTemplatesJson,
                DescribeTemplatesJson.Args(output = output.path),
            ).getOrThrow()

            val json = output.readText()
            json shouldContain "\"template\": \"domain.UseCase\""
            json shouldContain "\"conflict\": false"
            json shouldContain "\"pattern\":"
            json shouldContain "\"segment\":"
            json shouldNotContain "fileCount"
            json shouldNotContain "unresolvedPatterns"
        }
    }

    "JSON の captures に wildcardIndex と transform が出る" {
        val derived = architectureOf {
            "feature".group {
                "Screen".role {
                    layout {
                        "feature" / capture("feature") / "${capture("feature").pascalCase}Screen.kt".file().template { "" }
                    }
                }
            }
        }
        withTempProject { projectDir ->
            val output = projectDir.resolve("templateDescription.json")
            derived.process(
                DescribeTemplatesJson,
                DescribeTemplatesJson.Args(output = output.path),
            ).getOrThrow()

            val json = output.readText()
            json shouldContain "\"wildcardIndex\": 0"
            json shouldContain "\"transform\": \"pascalCase\""
            json shouldContain "\"transform\": null"
            json shouldContain "\"pattern\": \"feature/\${feature}/<feature.pascalCase>Screen.kt\""
        }
    }
})

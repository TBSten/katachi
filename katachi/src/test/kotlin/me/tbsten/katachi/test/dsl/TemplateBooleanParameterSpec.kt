package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.KatachiInvalidTemplateParameterValueException
import me.tbsten.katachi.dsl.KatachiMissingTemplateParameterException
import me.tbsten.katachi.dsl.internal.Template
import me.tbsten.katachi.dsl.template

/** Where [architectureWithTemplate] writes `.template { }`, as every message below prints it. */
private const val TEMPLATE_SITE: String = "TemplateDslSpecSupport.kt:20"

/** How `booleanParameter()` reads a value. */
class TemplateBooleanParameterSpec : FreeSpec({
    "booleanParameter" - {
        "true / false を Boolean として読める" {
            val arch = architectureWithTemplate {
                val withImpl by booleanParameter()
                "$withImpl:${withImpl::class.simpleName}"
            }

            arch.render(mapOf("withImpl" to "true")) shouldBe "true:Boolean"
            arch.render(mapOf("withImpl" to "false")) shouldBe "false:Boolean"
        }

        "渡さなければ default が使われる" {
            val arch = architectureWithTemplate {
                val withImpl by booleanParameter(default = true)
                "$withImpl"
            }

            arch.render() shouldBe "true"
        }

        "True・TRUE・yes・1 は読めずに落ち、Accepted values: true, false が文面に出る" {
            val arch = architectureWithTemplate {
                val withImpl by booleanParameter(default = true)
                "$withImpl"
            }

            for (raw in listOf("True", "TRUE", "yes", "1")) {
                val thrown = shouldThrow<KatachiInvalidTemplateParameterValueException> {
                    arch.render(mapOf("withImpl" to raw))
                }
                thrown.names shouldBe listOf("withImpl")
                thrown.message.orEmpty() shouldContain "Accepted values: true, false."
            }
            shouldThrow<KatachiInvalidTemplateParameterValueException> {
                arch.render(mapOf("withImpl" to "yes"))
            }.message shouldBe """
                Template of role "UseCase" declared at $TEMPLATE_SITE was given values it cannot read: withImpl.
                  withImpl="yes": withImpl is a booleanParameter() declared at TemplateBooleanParameterSpec.kt:40. Accepted values: true, false.
                Each parameter is read as the type it was declared with, and a value that does not fit is refused rather than guessed at.
                Pass a value it accepts as --arg, on the command line or in processors { args("template") { } }, e.g. --arg withImpl=true.
            """.trimIndent()
        }

        "空文字は false ではなく読めない値として落ちる" {
            val arch = architectureWithTemplate {
                val withImpl by booleanParameter()
                "$withImpl"
            }

            shouldThrow<KatachiInvalidTemplateParameterValueException> {
                arch.render(mapOf("withImpl" to ""))
            }.message.orEmpty() shouldContain "withImpl=\"\":"
        }

        "末尾に空白のある値は落ち、文面で値が引用符に囲まれて空白が見える" {
            val arch = architectureWithTemplate {
                val withImpl by booleanParameter()
                "$withImpl"
            }

            shouldThrow<KatachiInvalidTemplateParameterValueException> {
                arch.render(mapOf("withImpl" to "true "))
            }.message.orEmpty() shouldContain "withImpl=\"true \":"
        }

        "default があっても、読めない値は黙って default にならない" {
            val arch = architectureWithTemplate {
                val withImpl by booleanParameter(default = false)
                "$withImpl"
            }

            shouldThrow<KatachiInvalidTemplateParameterValueException> {
                arch.render(mapOf("withImpl" to "no"))
            }
        }

        "default が無く渡されもしなければ Missing の文面に true or false と出る" {
            val arch = architectureWithTemplate {
                val name by stringParameter()
                val withImpl by booleanParameter()
                "$name $withImpl"
            }

            val thrown = shouldThrow<KatachiMissingTemplateParameterException> { arch.render() }
            thrown.names shouldContainExactly listOf("name", "withImpl")
            thrown.message shouldBe """
                Template of role "UseCase" declared at $TEMPLATE_SITE was run without values for: name, withImpl.
                A parameter declared with no default has to be given a value on every run.
                Pass them as --arg, on the command line or in processors { args("template") { } }: --arg name=<value> --arg withImpl=<value>.
                withImpl takes true or false.
            """.trimIndent()
        }
    }
})

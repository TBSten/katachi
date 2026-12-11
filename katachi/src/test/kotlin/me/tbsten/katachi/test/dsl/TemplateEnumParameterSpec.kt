package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.KatachiEmptyEnumTemplateParameterException
import me.tbsten.katachi.dsl.KatachiInvalidTemplateParameterValueException
import me.tbsten.katachi.dsl.internal.Template
import me.tbsten.katachi.dsl.template

/** Where [architectureWithTemplate] writes `.template { }`, as every message below prints it. */
private const val TEMPLATE_SITE: String = "TemplateDslSpecSupport.kt:20"

/** How `enumParameter()` reads a value. */
class TemplateEnumParameterSpec : FreeSpec({
    "enumParameter" - {
        "エントリの名前で読める" {
            val arch = architectureWithTemplate {
                val visibility by enumParameter(Visibility.entries)
                "${visibility == Visibility.Internal}"
            }

            arch.render(mapOf("visibility" to "Internal")) shouldBe "true"
        }

        "大文字小文字が違うと読めず、Accepted values にエントリ名が並ぶ" {
            val arch = architectureWithTemplate {
                val visibility by enumParameter(default = Visibility.Public)
                "$visibility"
            }

            shouldThrow<KatachiInvalidTemplateParameterValueException> {
                arch.render(mapOf("visibility" to "internal"))
            }.message shouldBe """
                Template of role "UseCase" declared at $TEMPLATE_SITE was given values it cannot read: visibility.
                  visibility="internal": visibility is an enumParameter() of Visibility declared at TemplateEnumParameterSpec.kt:29 and takes an entry name spelled exactly as declared. Accepted values: Public, Internal.
                Each parameter is read as the type it was declared with, and a value that does not fit is refused rather than guessed at.
                Pass a value it accepts as --arg, on the command line or in processors { args("template") { } }, e.g. --arg visibility=Public.
            """.trimIndent()
        }

        "知らない名前は読めずに落ちる" {
            val arch = architectureWithTemplate {
                val visibility by enumParameter(Visibility.entries)
                "$visibility"
            }

            shouldThrow<KatachiInvalidTemplateParameterValueException> {
                arch.render(mapOf("visibility" to "Private"))
            }.names shouldBe listOf("visibility")
        }

        "文字列テンプレートに埋めるとエントリの名前になる" {
            val arch = architectureWithTemplate {
                val visibility by enumParameter(Visibility.entries)
                "$visibility"
            }

            arch.render(mapOf("visibility" to "Public")) shouldBe "Public"
        }

        "default つきの形と entries の形は同じように読める" {
            val required = architectureWithTemplate {
                val visibility by enumParameter(Visibility.entries)
                visibility.name
            }
            val withDefault = architectureWithTemplate {
                val visibility by enumParameter(default = Visibility.Public)
                visibility.name
            }

            for (raw in listOf("Public", "Internal")) {
                required.render(mapOf("visibility" to raw)) shouldBe
                    withDefault.render(mapOf("visibility" to raw))
            }
            withDefault.render() shouldBe "Public"
        }

        "エントリ本体を持つ enum でも default つきの形でエントリを取れる" {
            val arch = architectureWithTemplate {
                val shape by enumParameter(default = Shape.Circle)
                shape.name
            }

            arch.render(mapOf("shape" to "Square")) shouldBe "Square"
            shouldThrow<KatachiInvalidTemplateParameterValueException> {
                arch.render(mapOf("shape" to "Triangle"))
            }.message.orEmpty() shouldContain "enumParameter() of Shape declared at"
        }

        "エントリの無い enum は KatachiEmptyEnumTemplateParameterException で落ちる" {
            val arch = architectureWithTemplate {
                @Suppress("UNUSED_VARIABLE")
                val nothing by enumParameter(Nothingness.entries)
                ""
            }

            val thrown = shouldThrow<KatachiEmptyEnumTemplateParameterException> { arch.render() }
            thrown.role shouldBe TEMPLATE_ROLE
            thrown.message shouldBe """
                enumParameter() of role "UseCase" declared at TemplateEnumParameterSpec.kt:95 was given an enum with no entries.
                No --arg value could ever be read as it, so every run of this template would fail.
                Give the enum at least one entry, or declare the parameter with stringParameter().
            """.trimIndent()
        }
    }
})

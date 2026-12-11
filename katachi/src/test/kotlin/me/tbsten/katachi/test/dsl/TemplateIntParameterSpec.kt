package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.KatachiInvalidTemplateParameterValueException
import me.tbsten.katachi.dsl.internal.Template
import me.tbsten.katachi.dsl.template

/** Where [architectureWithTemplate] writes `.template { }`, as every message below prints it. */
private const val TEMPLATE_SITE: String = "TemplateDslSpecSupport.kt:20"

/** How `intParameter()` reads a value. */
class TemplateIntParameterSpec : FreeSpec({
    "intParameter" - {
        "負の数と + 付きの数を読める" {
            val arch = architectureWithTemplate {
                val pageSize by intParameter()
                "${pageSize + 1}"
            }

            arch.render(mapOf("pageSize" to "-1")) shouldBe "0"
            arch.render(mapOf("pageSize" to "+3")) shouldBe "4"
        }

        "小数・16進・アンダースコア付きは読めずに落ちる" {
            val arch = architectureWithTemplate {
                val pageSize by intParameter()
                "$pageSize"
            }

            for (raw in listOf("3.5", "0x10", "1_000", "")) {
                shouldThrow<KatachiInvalidTemplateParameterValueException> {
                    arch.render(mapOf("pageSize" to raw))
                }.message.orEmpty() shouldContain "takes a whole number, such as 0."
            }
        }

        "Int の範囲外は範囲外だと言い分けて落ちる" {
            val arch = architectureWithTemplate {
                val pageSize by intParameter(default = 20)
                "$pageSize"
            }

            shouldThrow<KatachiInvalidTemplateParameterValueException> {
                arch.render(mapOf("pageSize" to "99999999999"))
            }.message shouldBe """
                Template of role "UseCase" declared at $TEMPLATE_SITE was given values it cannot read: pageSize.
                  pageSize="99999999999": pageSize is an intParameter() declared at TemplateIntParameterSpec.kt:42, and that number is outside -2147483648..2147483647.
                Each parameter is read as the type it was declared with, and a value that does not fit is refused rather than guessed at.
                Pass a value it accepts as --arg, on the command line or in processors { args("template") { } }, e.g. --arg pageSize=20.
            """.trimIndent()
            shouldThrow<KatachiInvalidTemplateParameterValueException> {
                arch.render(mapOf("pageSize" to "2147483648"))
            }.message.orEmpty() shouldContain "outside -2147483648..2147483647"
        }

        "全角数字の桁あふれも範囲外として言い分けられる" {
            val arch = architectureWithTemplate {
                val pageSize by intParameter()
                "$pageSize"
            }

            shouldThrow<KatachiInvalidTemplateParameterValueException> {
                arch.render(mapOf("pageSize" to "９９９９９９９９９９９"))
            }.message.orEmpty() shouldContain "that number is outside"
        }

        "Int だけが読めないときも e.g. に具体的な値が出る（default があればその値）" {
            val withDefault = architectureWithTemplate {
                val pageSize by intParameter(default = 20)
                "$pageSize"
            }
            val withoutDefault = architectureWithTemplate {
                val pageSize by intParameter()
                "$pageSize"
            }

            val withDefaultMessage = shouldThrow<KatachiInvalidTemplateParameterValueException> {
                withDefault.render(mapOf("pageSize" to "x"))
            }.message.orEmpty()
            withDefaultMessage shouldContain "takes a whole number, such as 20."
            withDefaultMessage shouldContain "e.g. --arg pageSize=20."
            val withoutDefaultMessage = shouldThrow<KatachiInvalidTemplateParameterValueException> {
                withoutDefault.render(mapOf("pageSize" to "x"))
            }.message.orEmpty()
            withoutDefaultMessage shouldContain "takes a whole number, such as 0."
            withoutDefaultMessage shouldContain "e.g. --arg pageSize=0."
        }

        "default は上で宣言したパラメータから計算できる" {
            val arch = architectureWithTemplate {
                val name by stringParameter()
                val withImpl by booleanParameter(default = name.endsWith("Admin"))
                val pageSize by intParameter(default = name.length)
                "$withImpl $pageSize"
            }

            arch.render(mapOf("name" to "UserAdmin")) shouldBe "true 9"
        }
    }
})

package me.tbsten.katachi.test.processor

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.processor.KatachiDuplicateProcessorArgException
import me.tbsten.katachi.processor.KatachiInvalidProcessorArgForOptionException
import me.tbsten.katachi.processor.internal.parseProcessorCommandLine

/** `--arg-for` and `--definition-errors` on the processor command line. */
class ProcessorArgForSpec : FreeSpec({
    "--arg-for（1つの processor にだけ渡す引数）" - {
        "--arg-for=<key>:<name>=<value> は key ごとの引数として分解され、--arg とは混ざらない" {
            val parsed = parseProcessorCommandLine(
                arrayOf(
                    "--entry-point=com.example.MyEntryPoint",
                    "--processor=docs,layout",
                    "--arg-for=docs:outputDir=docs/architecture",
                    "--arg=roleName=GetUser",
                ),
            )

            parsed.args shouldBe mapOf("roleName" to "GetUser")
            parsed.argsFor shouldBe mapOf("docs" to mapOf("outputDir" to "docs/architecture"))
        }

        "値に : や = が入っていても、最初の : と その後の最初の = だけで割られる" {
            parseProcessorCommandLine(
                arrayOf(
                    "--entry-point=com.example.MyEntryPoint",
                    "--processor=template",
                    "--arg-for=template:invokeImpl=a:b=c",
                ),
            ).argsFor shouldBe mapOf("template" to mapOf("invokeImpl" to "a:b=c"))
        }

        "--arg-for が無ければ argsFor は空" {
            parseProcessorCommandLine(
                arrayOf("--entry-point=com.example.MyEntryPoint", "--processor=layout"),
            ).argsFor shouldBe emptyMap()
        }

        "形が <key>:<name>=<value> でなければ落ちる" {
            listOf(
                "--arg-for=docs",
                "--arg-for=docs:outputDir",
                "--arg-for=:outputDir=x",
                "--arg-for=docs:=x",
            ).forEach { token ->
                val thrown = shouldThrow<KatachiInvalidProcessorArgForOptionException> {
                    parseProcessorCommandLine(
                        arrayOf("--entry-point=com.example.MyEntryPoint", "--processor=docs", token),
                    )
                }
                thrown.argument shouldBe token
                thrown.processorKey shouldBe null
            }
        }

        "--processor で選ばれていない key 宛ての --arg-for は落ちる" {
            val thrown = shouldThrow<KatachiInvalidProcessorArgForOptionException> {
                parseProcessorCommandLine(
                    arrayOf(
                        "--entry-point=com.example.MyEntryPoint",
                        "--processor=layout",
                        "--arg-for=docs:outputDir=x",
                    ),
                )
            }
            thrown.processorKey shouldBe "docs"
            thrown.selectedKeys shouldBe listOf("layout")
        }

        "同じ key と name の --arg-for が2回あれば落ちる" {
            val thrown = shouldThrow<KatachiDuplicateProcessorArgException> {
                parseProcessorCommandLine(
                    arrayOf(
                        "--entry-point=com.example.MyEntryPoint",
                        "--processor=docs",
                        "--arg-for=docs:outputDir=a",
                        "--arg-for=docs:outputDir=b",
                    ),
                )
            }
            thrown.key shouldBe "docs:outputDir"
        }
    }

    "--definition-errors" - {
        val base = arrayOf("--entry-point=com.example.MyEntryPoint", "--processor=internalDefinitionJson")

        "無ければ null" {
            parseProcessorCommandLine(base).definitionErrorsPath shouldBe null
        }

        "渡した path をそのまま持つ" {
            parseProcessorCommandLine(base + "--definition-errors=build/katachi/definition-errors.json")
                .definitionErrorsPath shouldBe "build/katachi/definition-errors.json"
        }

        "2回あれば後のものを使い、新しい例外は作らない" {
            parseProcessorCommandLine(base + "--definition-errors=a.json" + "--definition-errors=b.json")
                .definitionErrorsPath shouldBe "b.json"
        }

        "空の path は無いものとして扱う" {
            parseProcessorCommandLine(base + "--definition-errors=").definitionErrorsPath shouldBe null
        }
    }
})

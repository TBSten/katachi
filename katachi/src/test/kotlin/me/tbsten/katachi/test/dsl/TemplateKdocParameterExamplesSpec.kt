package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.Template
import me.tbsten.katachi.dsl.internal.evaluateTemplate
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.template

private fun Architecture.only() = flattenLayout().mapNotNull { it[Template] }.single()

private fun Architecture.run(role: String, values: Map<String, String>, captures: Set<String> = emptySet()) =
    evaluateTemplate(only(), role, values, captureNames = captures)

/** The KDoc examples of LayoutFile.template and TemplateParameter. */
class TemplateKdocParameterExamplesSpec : FreeSpec({
    "LayoutFile.template の例" {
        val arch = architecture {
            "domain".group {
                "UseCase".role {
                    layout {
                        "useCase" / "${capture("name")}UseCase.kt".file()
                            .template {
                                val name = captureValue("name")
                                "interface ${name}UseCase"
                            }
                    }
                }
            }
        }
        arch.run("UseCase", mapOf("name" to "GetUser"), setOf("name")) shouldBe "interface GetUserUseCase"
    }

    "TemplateParameter の例" - {
        "宣言に使う引数だけを持つ template が動く" {
            val arch = architecture {
                "UseCase".role {
                    layout {
                        "useCase" / "${capture("name")}UseCase.kt".file()
                            .template {
                                val name = captureValue("name")
                                val implBody by stringParameter(default = """TODO("not implemented")""")
                                "// ${name}UseCase: $implBody"
                            }
                    }
                }
            }
            arch.run("UseCase", mapOf("name" to "A"), setOf("name")) shouldBe "// AUseCase: TODO(\"not implemented\")"
        }

        "provideDelegate の例: 読まない引数も受け付ける名前になる" {
            val arch = architecture {
                "UseCase".role {
                    layout {
                        "useCase" / "${capture("name")}UseCase.kt".file()
                            .template {
                                @Suppress("UNUSED_VARIABLE")
                                val packageName by stringParameter(default = "com.example")
                                val name = captureValue("name")

                                "interface ${name}UseCase"
                            }
                    }
                }
            }
            arch.run("UseCase", mapOf("name" to "A"), setOf("name")) shouldBe "interface AUseCase"
        }
    }
})

package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.KatachiDuplicateTemplateParameterException
import me.tbsten.katachi.dsl.KatachiEmptyEnumTemplateParameterException
import me.tbsten.katachi.dsl.KatachiInvalidTemplateParameterValueException
import me.tbsten.katachi.dsl.KatachiMissingTemplateParameterException
import me.tbsten.katachi.dsl.KatachiTemplateParameterReusedException
import me.tbsten.katachi.dsl.KatachiUnboundTemplateParameterException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.Template
import me.tbsten.katachi.dsl.internal.evaluateTemplate
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.template

private fun Architecture.only() = flattenLayout().mapNotNull { it[Template] }.single()

private fun Architecture.run(role: String, values: Map<String, String>, captures: Set<String> = emptySet()) =
    evaluateTemplate(only(), role, values, captureNames = captures)

/** The KDoc examples of the template parameter exceptions. */
class TemplateKdocExceptionExamplesSpec : FreeSpec({
    "例外の例" - {
        "KatachiUnboundTemplateParameterException" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "useCase" / "UseCase.kt".file()
                                .template {
                                    val name = stringParameter()
                                    "interface ${name}UseCase"
                                }
                        }
                    }
                }
            }
            arch.allRoles.single().name shouldBe "UseCase"
            shouldThrow<KatachiUnboundTemplateParameterException> { arch.run("UseCase", emptyMap()) }
        }

        "KatachiDuplicateTemplateParameterException" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "useCase" / "UseCase.kt".file()
                                .template {
                                    val name by stringParameter()
                                    run { val name by stringParameter(default = "other") }
                                    "interface ${name}UseCase"
                                }
                        }
                    }
                }
            }
            shouldThrow<KatachiDuplicateTemplateParameterException> { arch.run("UseCase", mapOf("name" to "A")) }
        }

        "KatachiTemplateParameterReusedException" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "useCase" / "UseCase.kt".file()
                                .template {
                                    val shared = stringParameter()
                                    val name by shared
                                    val other by shared
                                    "interface ${name}${other}UseCase"
                                }
                        }
                    }
                }
            }
            shouldThrow<KatachiTemplateParameterReusedException> { arch.run("UseCase", mapOf("name" to "A")) }
        }

        "KatachiMissingTemplateParameterException" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "useCase" / "UseCase.kt".file()
                                .template {
                                    val name by stringParameter()
                                    "interface ${name}UseCase"
                                }
                        }
                    }
                }
            }
            shouldThrow<KatachiMissingTemplateParameterException> { arch.run("UseCase", emptyMap()) }.names shouldBe
                listOf("name")
        }

        "KatachiInvalidTemplateParameterValueException" {
            val arch = architecture {
                "data".group {
                    "Repository".role {
                        layout {
                            "repository" / "Repository.kt".file()
                                .template {
                                    val name by stringParameter()
                                    val withImpl by booleanParameter(default = true)
                                    "interface ${name}Repository // withImpl=$withImpl"
                                }
                        }
                    }
                }
            }
            shouldThrow<KatachiInvalidTemplateParameterValueException> {
                arch.run("Repository", mapOf("name" to "User", "withImpl" to "yes"))
            }.names shouldBe listOf("withImpl")
        }

        "KatachiEmptyEnumTemplateParameterException の例は空でない enum なので投げない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "useCase" / "GetUserUseCase.kt".file()
                                .template {
                                    val visibility by enumParameter(Visibility.entries)
                                    "${visibility.name.lowercase()} class GetUserUseCase"
                                }
                        }
                    }
                }
            }
            arch.allRoles.single().name shouldBe "UseCase"
            arch.run("UseCase", mapOf("visibility" to "Public")) shouldBe "public class GetUserUseCase"
            KatachiEmptyEnumTemplateParameterException::class.simpleName shouldBe
                "KatachiEmptyEnumTemplateParameterException"
        }
    }
})

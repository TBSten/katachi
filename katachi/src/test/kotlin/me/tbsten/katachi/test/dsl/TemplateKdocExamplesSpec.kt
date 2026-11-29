package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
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

/**
 * The `.template { }` examples in the KDoc of `TemplateScope`, `TemplateParameter`, `LayoutFile.template`
 * and the template exceptions, copied here to check they do what the KDoc says.
 */
class TemplateKdocExamplesSpec : FreeSpec({
    "TemplateScope" - {
        "Example 1 は名前付き capture で宣言でき、既定値つきの引数を書く" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "useCase" / "${capture("name")}UseCase.kt".file()
                                .template {
                                    val name = captureValue("name")
                                    val implBody by stringParameter(default = """TODO("not implemented")""")
                                    """
                                    interface ${name}UseCase {
                                        suspend operator fun invoke()
                                    }

                                    class ${name}UseCaseImpl : ${name}UseCase {
                                        override suspend fun invoke() {
                                            $implBody
                                        }
                                    }
                                    """.trimIndent()
                                }
                        }
                    }
                }
            }
            arch.run("UseCase", mapOf("name" to "GetUser"), setOf("name")) shouldBe
                "interface GetUserUseCase {\n    suspend operator fun invoke()\n}\n\n" +
                "class GetUserUseCaseImpl : GetUserUseCase {\n    override suspend fun invoke() {\n" +
                "        TODO(\"not implemented\")\n    }\n}"
        }

        "stringParameter の例" {
            val arch = architecture {
                "UseCase".role {
                    layout {
                        "useCase" / "${capture("name")}UseCase.kt".file()
                            .template {
                                val implBody by stringParameter(default = """TODO("not implemented")""")
                                val comment by stringParameter()
                                "// $comment: ${captureValue("name")}UseCase { $implBody }"
                            }
                    }
                }
            }
            arch.run("UseCase", mapOf("name" to "GetUser", "comment" to "hello"), setOf("name")) shouldBe
                "// hello: GetUserUseCase { TODO(\"not implemented\") }"
        }

        "booleanParameter・intParameter・enumParameter の例" {
            val bool = architecture {
                "Repository".role {
                    layout {
                        "repository" / "${capture("name")}Repository.kt".file()
                            .template {
                                val name = captureValue("name")
                                val suspending by booleanParameter(default = true)
                                val modifier = if (suspending) "suspend " else ""
                                "interface ${name}Repository { ${modifier}fun all(): List<$name> }"
                            }
                    }
                }
            }
            bool.run("Repository", mapOf("name" to "User", "suspending" to "false"), setOf("name")) shouldBe
                "interface UserRepository { fun all(): List<User> }"

            val int = architecture {
                "Pager".role {
                    layout {
                        "pager" / "${capture("name")}Pager.kt".file()
                            .template {
                                val name = captureValue("name")
                                val pageSize by intParameter(default = 20)
                                "const val ${name}_PAGE_SIZE: Int = $pageSize"
                            }
                    }
                }
            }
            int.run("Pager", mapOf("name" to "User", "pageSize" to "50"), setOf("name")) shouldBe
                "const val User_PAGE_SIZE: Int = 50"

            val entries = architecture {
                "Any".role {
                    layout {
                        "any" / "${capture("name")}.kt".file()
                            .template {
                                val name = captureValue("name")
                                val visibility by enumParameter(Visibility.entries)
                                "${visibility.name.lowercase()} class $name"
                            }
                    }
                }
            }
            entries.run("Any", mapOf("name" to "User", "visibility" to "Internal"), setOf("name")) shouldBe
                "internal class User"

            val default = architecture {
                "Any".role {
                    layout {
                        "any" / "${capture("name")}.kt".file()
                            .template {
                                val name = captureValue("name")
                                val visibility by enumParameter(default = Visibility.Public)
                                "${visibility.name.lowercase()} class $name"
                            }
                    }
                }
            }
            default.run("Any", mapOf("name" to "User"), setOf("name")) shouldBe "public class User"
        }

        "captureValue の例（module の capture と file の capture）" {
            val arch = architecture {
                "Screen".role {
                    layout {
                        "feature" / capture("feature") / "${capture("name")}Screen.kt".file()
                            .template {
                                val name = captureValue("name")
                                val feature = captureValue("feature")
                                "package com.example.feature.$feature\n\nfun ${name}Screen() {}"
                            }
                    }
                }
            }
            arch.run("Screen", mapOf("feature" to "home", "name" to "Home"), setOf("feature", "name")) shouldBe
                "package com.example.feature.home\n\nfun HomeScreen() {}"
        }

        "isPreview の例" {
            val arch = architecture {
                "Any".role {
                    layout {
                        "any" / "${capture("resource")}.kt".file()
                            .template {
                                val resource = captureValue("resource")
                                require(isPreview || resource.all { it.isLetterOrDigit() }) {
                                    "resource must be alphanumeric, was $resource"
                                }
                                "// $resource"
                            }
                    }
                }
            }
            val template = arch.only()
            evaluateTemplate(template, "Any", mapOf("resource" to "\${resource}"), captureNames = setOf("resource"), isPreview = true) shouldBe
                "// \${resource}"
            shouldThrow<IllegalArgumentException> {
                evaluateTemplate(template, "Any", mapOf("resource" to "a-b"), captureNames = setOf("resource"))
            }
        }
    }
})

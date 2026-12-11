package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.KatachiDuplicateTemplateParameterException
import me.tbsten.katachi.dsl.KatachiTemplateParameterReusedException
import me.tbsten.katachi.dsl.KatachiUnboundTemplateParameterException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.Template
import me.tbsten.katachi.dsl.internal.evaluateTemplate
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.template

/** The checks every template parameter shares, applied to the typed ones, alone and combined. */
class TemplateTypedParameterSharedCheckSpec : FreeSpec({
    "既存の例外は型を問わず働く" - {
        "by を書かなかった booleanParameter は未束縛として落ち、文面に booleanParameter() と出る" {
            val arch = architectureWithTemplate {
                val withImpl = booleanParameter()
                "$withImpl"
            }

            val message = shouldThrow<KatachiUnboundTemplateParameterException> { arch.render() }
                .message.orEmpty()
            message shouldContain "Write it as `val name by booleanParameter()`."
            message shouldNotContain "stringParameter()"
        }

        "1 つの intParameter を 2 つのプロパティで使うと、文面に intParameter() と出る" {
            val arch = architectureWithTemplate {
                val shared = intParameter(default = 1)
                val first by shared
                val second by shared
                "$first$second"
            }

            shouldThrow<KatachiTemplateParameterReusedException> { arch.render() }
                .message.orEmpty() shouldContain "Call intParameter() once per parameter."
        }

        "同じ名前を string と boolean で宣言すると重複として落ちる" {
            val arch = architectureWithTemplate {
                val name by stringParameter()
                run {
                    @Suppress("UNUSED_VARIABLE")
                    val name by booleanParameter(default = true)
                }
                name
            }

            shouldThrow<KatachiDuplicateTemplateParameterException> { arch.render() }
                .name shouldBe "name"
        }
    }

    "型を組み合わせる" - {
        "TemplateScope の KDoc の Example 2 がそのとおりに動く（id で選んだ側だけを評価する）" {
            val arch = architecture {
                "data".group {
                    "Repository".role {
                        layout {
                            "repository" / "${capture("name")}Repository.kt".file().template(id = "repository") {
                                val name = captureValue("name")
                                val pageSize by intParameter(default = 20)
                                val visibility by enumParameter(default = Visibility.Public)
                                "${visibility.name.lowercase()} interface ${name}Repository { val pageSize: Int get() = $pageSize }"
                            }
                            "repository" / "${capture("name")}RepositoryImpl.kt".file().template(id = "repositoryImpl") {
                                val name = captureValue("name")
                                val visibility by enumParameter(default = Visibility.Public)
                                "${visibility.name.lowercase()} class ${name}RepositoryImpl : ${name}Repository"
                            }
                        }
                    }
                }
            }
            arch.allRoles.single().name shouldBe "Repository"

            val templates = arch.flattenLayout().mapNotNull { it[Template] }.distinct()
            templates.map { it.id } shouldBe listOf("repository", "repositoryImpl")

            val repository = templates.single { it.id == "repository" }
            val content = evaluateTemplate(
                repository,
                "Repository",
                mapOf("name" to "User", "pageSize" to "50", "visibility" to "Internal"),
                captureNames = setOf("name"),
            )
            content shouldBe "internal interface UserRepository { val pageSize: Int get() = 50 }"
        }
    }
})

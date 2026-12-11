package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.KatachiDuplicateTemplateException
import me.tbsten.katachi.dsl.KatachiDuplicateTemplateIdException
import me.tbsten.katachi.dsl.KatachiMissingTemplateIdException
import me.tbsten.katachi.dsl.KatachiTemplateOnWildcardException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.Template
import me.tbsten.katachi.dsl.internal.evaluateTemplate
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.test.check.repositoryOf

private fun Architecture.only() = flattenLayout().mapNotNull { it[Template] }.single()

private fun Architecture.run(role: String, values: Map<String, String>, captures: Set<String> = emptySet()) =
    evaluateTemplate(only(), role, values, captureNames = captures)

/** The KDoc examples of the exceptions about declaring templates: duplicates, ids and wildcards. */
class TemplateKdocDeclarationExceptionExamplesSpec : FreeSpec({
    "例外の例" - {
        "KatachiDuplicateTemplateException" {
            val thrown = shouldThrow<KatachiDuplicateTemplateException> {
                architecture {
                    "domain".group {
                        "UseCase".role {
                            layout {
                                "useCase" / "${capture("name")}UseCase.kt".file()
                                    .template { "a" }
                                    .template { "b" }
                            }
                        }
                    }
                }.validate(repositoryOf {})
            }
            thrown.role shouldBe "domain.UseCase"
        }

        "KatachiDuplicateTemplateIdException" {
            val thrown = shouldThrow<KatachiDuplicateTemplateIdException> {
                architecture {
                    "data".group {
                        "Repository".role {
                            layout {
                                "repository" / "${capture("name")}Repository.kt".file()
                                    .template(id = "repository") { "" }
                                "repository" / "${capture("name")}RepositoryImpl.kt".file()
                                    .template(id = "repository") { "" }
                            }
                        }
                    }
                }.validate(repositoryOf {})
            }
            thrown.id shouldBe "repository"
        }

        "KatachiMissingTemplateIdException" {
            val thrown = shouldThrow<KatachiMissingTemplateIdException> {
                architecture {
                    "data".group {
                        "Repository".role {
                            layout {
                                "repository" / "${capture("name")}Repository.kt".file()
                                    .template { "" }
                                "repository" / "${capture("name")}RepositoryImpl.kt".file()
                                    .template(id = "impl") { "" }
                            }
                        }
                    }
                }.validate(repositoryOf {})
            }
            thrown.role shouldBe "data.Repository"
        }

        "KatachiTemplateOnWildcardException" {
            val thrown = shouldThrow<KatachiTemplateOnWildcardException> {
                architecture {
                    "data".group {
                        "Repository".role {
                            layout {
                                "repository" / "*Repository.kt".file()
                                    .template { "" }
                            }
                        }
                    }
                }.validate(repositoryOf {})
            }
            thrown.role shouldBe "data.Repository"
        }
    }
})

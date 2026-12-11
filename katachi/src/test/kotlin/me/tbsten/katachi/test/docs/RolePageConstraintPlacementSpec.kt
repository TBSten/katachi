package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.kotlin.ktFile

/** Where a constraint's section goes on the Role page, and when it is not asked for. */
class RolePageConstraintPlacementSpec : FreeSpec({
    "節の置き場所" - {
        "節は ## Constraints の後、## Examples の前に出る" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        example("GetUserUseCase")
                        fileConstraint("has a section", check = DescribedConstraint { "## Custom\n\nBody." })
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }

            arch.page("domain/UseCase.md") shouldContain
                """
                ## Constraints

                - [has a section](#custom)

                ## Custom

                Body.

                ## Examples

                - `GetUserUseCase`
                """.trimIndent()
        }

        "複数の制約の節は書いた順に並ぶ" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("first", check = DescribedConstraint { "## First" })
                        layout {
                            "useCase" {
                                fileConstraint("second", check = DescribedConstraint { "## Second" })
                                "*UseCase".ktFile()
                            }
                        }
                    }
                }
            }

            arch.page("domain/UseCase.md").trimEnd().lines().takeLast(3) shouldBe listOf("## First", "", "## Second")
        }

        "前後の空行は落とし、空の節は出さない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("trimmed", check = DescribedConstraint { "\n\n## Trimmed\n\nBody.\n\n\n" })
                        fileConstraint("blank", check = DescribedConstraint { "  \n  " })
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }

            arch.page("domain/UseCase.md") shouldContain "- blank\n\n## Trimmed\n\nBody.\n"
            arch.page("domain/UseCase.md").endsWith("## Trimmed\n\nBody.\n") shouldBe true
        }

        "節を書かない制約しかない役割のページは今と同じ" {
            val withoutSection = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("has a name") { emptyList() }
                        fileConstraint("no section", check = DescribedConstraint { null })
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }
            val plain = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("has a name") { emptyList() }
                        fileConstraint("no section") { emptyList() }
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }

            withoutSection.page("domain/UseCase.md") shouldBe plain.page("domain/UseCase.md")
        }

        "名前が違えば、同じ場所で書いた制約の節はそれぞれ出る" {
            val site = DeclarationSite("UseCaseRole.kt", 12)
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("first", site, check = DescribedConstraint { "## First" })
                        fileConstraint("second", site, check = DescribedConstraint { "## Second" })
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }

            val page = arch.page("domain/UseCase.md")
            page shouldContain "## First"
            page shouldContain "## Second"
        }

        "節を書くときに投げた例外は、そのまま生成を止める" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint(check = DescribedConstraint { throw IllegalStateException("cannot describe") })
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }

            shouldThrow<IllegalStateException> { arch.documents() }.message shouldBe "cannot describe"
        }

        "ドキュメントを出さない役割の制約には節を聞かない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        documented = false
                        fileConstraint(check = DescribedConstraint { throw IllegalStateException("asked") })
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }

            ("domain/UseCase.md" in arch.documents().keys) shouldBe false
        }
    }
})

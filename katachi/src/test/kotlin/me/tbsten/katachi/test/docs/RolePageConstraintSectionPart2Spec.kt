package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.kotlin.ktFile

/** Continues [RolePageConstraintSectionSpec]. */
class RolePageConstraintSectionPart2Spec : FreeSpec({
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

        "同じ制約を 2 か所に配っても節は 1 つ" {
            val shared = DescribedConstraint { "## Shared" }
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint(check = shared)
                                "*.kt".file()
                            }
                            "beta" {
                                fileConstraint(check = shared)
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            arch.page("domain/UseCase.md").split("## Shared").size shouldBe 2
        }

        "同じ場所・同じ名前で書いた制約は、別のインスタンスでも節は 1 つ" {
            // A block that builds its check, run once per place it is handed to: what a
            // constraint inside a wildcard module key looks like, one instance per module.
            val site = DeclarationSite("UseCaseRole.kt", 12)
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            for (directory in listOf("alpha", "beta")) {
                                directory {
                                    fileConstraint("built", site, check = DescribedConstraint { "## Built" })
                                    "*.kt".file()
                                }
                            }
                        }
                    }
                }
            }

            val page = arch.page("domain/UseCase.md")
            page.split("## Built").size shouldBe 2
            page shouldContain "- [built](#built)\n"
            // Handed to two places, listed once.
            page.split("- [built]").size shouldBe 2
        }

        "同じ制約に名前を付けて 2 か所に配ると、どちらの項目も畳み先の節へのリンクで、項目は 1 つ" {
            val shared = DescribedConstraint { "## Shared" }
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("shared", check = shared)
                                "*.kt".file()
                            }
                            "beta" {
                                fileConstraint("shared", check = shared)
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            val page = arch.page("domain/UseCase.md")
            page shouldContain "- [shared](#shared)\n"
            page.split("- [shared]").size shouldBe 2
            page.split("## Shared").size shouldBe 2
        }

        "同じ制約を別の名前で 2 か所に配ると、項目は名前の数だけ出て、どちらも同じ節へのリンクになる" {
            val shared = DescribedConstraint { "## Shared" }
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("first", check = shared)
                                "*.kt".file()
                            }
                            "beta" {
                                fileConstraint("second", check = shared)
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            val page = arch.page("domain/UseCase.md")
            page shouldContain "- [first](#shared)\n"
            page shouldContain "- [second](#shared)\n"
        }

        "ページ内で見出しが重なるときは、サイトと同じ接尾辞を付けたリンクになる" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("one", check = DescribedConstraint { "## Rules\n\nA." })
                        fileConstraint("two", check = DescribedConstraint { "## Rules\n\nB." })
                        fileConstraint("clash", check = DescribedConstraint { "## Constraints\n\nC." })
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }

            val page = arch.page("domain/UseCase.md")
            page shouldContain "- [one](#rules)\n"
            page shouldContain "- [two](#rules-1)\n"
            page shouldContain "- [clash](#constraints-1)"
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

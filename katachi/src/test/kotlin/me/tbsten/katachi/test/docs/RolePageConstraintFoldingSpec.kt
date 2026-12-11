package me.tbsten.katachi.test.docs

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.kotlin.ktFile

/** One constraint handed to several places: its section is written once and every item links to it. */
class RolePageConstraintFoldingSpec : FreeSpec({
    "節の畳み込み" - {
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
    }
})

package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.kotlin.ktFile

/** The ## Constraints and ## Examples sections of a Role page. */
class RolePageConstraintsAndExamplesSpec : FreeSpec({
    "## Constraints" - {
        "名前を付けた制約だけが並ぶ" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("invoke を持つこと") { emptyList() }
                        fileConstraint { emptyList() }
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }

            withClue("名前を書けばドキュメントに載る、というのが名前を書く動機になっている") {
                arch.page("domain/UseCase.md") shouldContain
                    """
                    ## Constraints

                    - invoke を持つこと
                    """.trimIndent()
            }
        }

        "layout の中で名前を付けた制約も出る" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "useCase" {
                                fileConstraint("public であること") { emptyList() }
                                "*UseCase".ktFile()
                            }
                        }
                    }
                }
            }

            arch.page("domain/UseCase.md") shouldContain "- public であること"
        }

        "役割の制約が先、layout の中の制約が後に並ぶ" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("役割ぜんたいの制約") { emptyList() }
                        layout {
                            "useCase" {
                                fileConstraint("この置き場所だけの制約") { emptyList() }
                                "*UseCase".ktFile()
                            }
                        }
                    }
                }
            }

            arch.page("domain/UseCase.md") shouldContain
                """
                - 役割ぜんたいの制約
                - この置き場所だけの制約
                """.trimIndent()
        }

        "名前の無い制約は既定の名前 fileConstraint で節に出る" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint { emptyList() }
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }

            arch.page("domain/UseCase.md") shouldContain "- fileConstraint"
        }

        "他の役割の制約は混ざらない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("ユースケースの制約") { emptyList() }
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                    "Repository".role {
                        fileConstraint("リポジトリの制約") { emptyList() }
                        layout { "repository" / "*Repository".ktFile() }
                    }
                }
            }

            arch.page("domain/UseCase.md") shouldNotContain "リポジトリの制約"
        }
    }

    "## Examples" - {
        "example が 名前 ... 説明 の形で並ぶ" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        example("GetRecommendedProductListUseCase", "おすすめの商品リストを取得する")
                        example("ToggleProductFavorite", "商品のいいね状態を切り替える")
                    }
                }
            }

            arch.page("domain/UseCase.md") shouldContain
                """
                ## Examples

                - `GetRecommendedProductListUseCase` ... おすすめの商品リストを取得する
                - `ToggleProductFavorite` ... 商品のいいね状態を切り替える
                """.trimIndent()
        }

        "example が1つも無ければ節ごと出ない" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            arch.page("domain/UseCase.md") shouldNotContain "## Examples"
        }

        "description の無い example は名前だけが出て、... と説明は付かない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        example("SignOutUseCase")
                    }
                }
            }

            arch.page("domain/UseCase.md") shouldContain
                """
                ## Examples

                - `SignOutUseCase`
                """.trimIndent()
        }

        "description のある example と無い example が混ざると、無いものだけ名前だけになる" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        example("GetRecommendedProductListUseCase", "おすすめの商品リストを取得する")
                        example("SignOutUseCase")
                    }
                }
            }

            arch.page("domain/UseCase.md") shouldContain
                """
                ## Examples

                - `GetRecommendedProductListUseCase` ... おすすめの商品リストを取得する
                - `SignOutUseCase`
                """.trimIndent()
        }
    }
})

package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

/**
 * What a role's own page says, section by section.
 *
 * The placement table has a spec of its own, [PlacementSpec], because what goes in its two
 * left-hand columns is a question about the layout rather than about the page.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class RolePageSpec : FreeSpec({
    "見出しと summary" - {
        "見出しは title、その下に summary が1行で出る" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        title = "ユースケース"
                        summary = "各画面で発生するアプリ固有の1つの振る舞いを表す。"
                    }
                }
            }

            arch.page("domain/UseCase.md") shouldBe
                """
                [Architecture](../README.md) / [domain](README.md)

                # ユースケース

                各画面で発生するアプリ固有の1つの振る舞いを表す。
                """.trimIndent() + "\n"
        }

        "title が無ければ識別子が見出しになる" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            arch.page("domain/UseCase.md") shouldBe "[Architecture](../README.md) / [domain](README.md)\n\n# UseCase\n"
        }
    }

    "description" - {
        "見出しと summary の直後に、改行ごとそのまま出る" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        title = "ユースケース"
                        summary = "1つの振る舞い"
                        description = """
                            UI はユースケースだけを呼ぶ。

                            ### やっていいこと
                            - 複数のリポジトリにまたがること
                        """.trimIndent()
                    }
                }
            }

            withClue("見出しレベルを katachi が動かすと、そのまま保持するという約束が崩れる") {
                arch.page("domain/UseCase.md") shouldBe
                    """
                    [Architecture](../README.md) / [domain](README.md)

                    # ユースケース

                    1つの振る舞い

                    UI はユースケースだけを呼ぶ。

                    ### やっていいこと
                    - 複数のリポジトリにまたがること
                    """.trimIndent() + "\n"
            }
        }

        "前後の空行は落として差し込む" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role { description = "\n\n本文。\n\n" }
                }
            }

            arch.page("domain/UseCase.md") shouldBe
                """
                [Architecture](../README.md) / [domain](README.md)

                # UseCase

                本文。
                """.trimIndent() + "\n"
        }

        "summary が無くても見出しの直後に出る" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role { description = "本文だけを書いた役割。" }
                }
            }

            arch.page("domain/UseCase.md") shouldBe
                """
                [Architecture](../README.md) / [domain](README.md)

                # UseCase

                本文だけを書いた役割。
                """.trimIndent() + "\n"
        }
    }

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

    "パンくず" - {
        // 役割ページは葉で、読み手が最初に降り立つ場所。ここから上に戻る手段が無いと、
        // group README と全体の索引にたどり着けない。コンテナページ側のパンくずは
        // ContainerPageSpec が見ている。
        "自分を並べている group までが順に出る" {
            val arch = architecture {
                "domain".group {
                    title = "ドメイン"
                    "UseCase".role { }
                }
            }

            arch.page("domain/UseCase.md") shouldBe
                """
                [Architecture](../README.md) / [ドメイン](README.md)

                # UseCase
                """.trimIndent() + "\n"
        }

        "ネストが深くなると段数だけが増える" {
            val arch = architecture {
                "ui".group {
                    "screen".group {
                        "Screen".role { }
                    }
                }
            }

            arch.page("ui/screen/Screen.md") shouldBe
                """
                [Architecture](../../README.md) / [ui](../README.md) / [screen](README.md)

                # Screen
                """.trimIndent() + "\n"
        }

        "group に属さない役割はルートの README だけを指す" {
            val arch = architecture { "Changelog".role { } }

            arch.page("Changelog.md") shouldBe "[Architecture](README.md)\n\n# Changelog\n"
        }
    }

    "節の並び" {
        val arch = architecture {
            "domain".group {
                "UseCase".role {
                    summary = "1つの振る舞い"
                    description = "本文。"
                    example("GetUserUseCase", "ユーザーを取得する")
                    fileConstraint("public であること") { emptyList() }
                    layout { "useCase" / "*UseCase".ktFile() }
                }
            }
        }

        arch.page("domain/UseCase.md") shouldBe
            """
            [Architecture](../README.md) / [domain](README.md)

            # UseCase

            1つの振る舞い

            本文。

            ## Placement

            | Path | When to use |
            |---|---|
            | `useCase/*UseCase.kt` |  |

            ## Constraints

            - public であること

            ## Examples

            - `GetUserUseCase` ... ユーザーを取得する
            """.trimIndent() + "\n"
    }
})

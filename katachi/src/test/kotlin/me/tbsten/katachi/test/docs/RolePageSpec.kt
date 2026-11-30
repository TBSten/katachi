package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.description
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
})

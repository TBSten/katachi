package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

/**
 * What a container says about itself, above the list of what it holds.
 *
 * `summary` and `description` mean on a group exactly what they mean on a role, so they are
 * placed where a role page places them: the one line straight under the heading, the free-form
 * body below it, and everything katachi assembles after both.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class ContainerBodySpec : FreeSpec({
    "group の description" - {
        "見出しの直後に、改行ごとそのまま出る" {
            val arch = architecture {
                "api".group {
                    title = "API"
                    description = """
                        HTTP に面するものを集めた層。

                        ### 置かないもの
                        - ドメインの判断
                    """.trimIndent()
                    "Controller".role { }
                }
            }

            withClue("役割ページの description と同じ位置・同じ扱い") {
                arch.page("api/README.md") shouldBe
                    """
                    [Architecture](../README.md)

                    # API

                    HTTP に面するものを集めた層。

                    ### 置かないもの
                    - ドメインの判断

                    | Role | Summary |
                    |---|---|
                    | [Controller](./Controller.md) |  |
                    """.trimIndent() + "\n"
            }
        }

        "summary が先、description が後に並ぶ" {
            val arch = architecture {
                "api".group {
                    title = "API"
                    summary = "HTTP に面するもの"
                    description = "本文。"
                }
            }

            arch.page("api/README.md") shouldBe
                """
                [Architecture](../README.md)

                # API

                HTTP に面するもの

                本文。
                """.trimIndent() + "\n"
        }

        "前後の空行は落として差し込む" {
            val arch = architecture {
                "api".group { description = "\n\n本文。\n\n" }
            }

            arch.page("api/README.md") shouldBe
                """
                [Architecture](../README.md)

                # api

                本文。
                """.trimIndent() + "\n"
        }

        "どちらも書かなければ、見出しの下には何も足さない" {
            val arch = architecture { "api".group { } }

            arch.page("api/README.md") shouldBe "[Architecture](../README.md)\n\n# api\n"
        }
    }

    "ルートの README にも同じ位置で出る" {
        val arch = architecture {
            description = "このリポジトリの全体像。"
            "api".group { }
        }

        arch.page("README.md") shouldBe
            """
            # Architecture documentation

            このリポジトリの全体像。

            ## Document map

            ### [api](./api/README.md)

            ## api
            """.trimIndent() + "\n"
    }
})

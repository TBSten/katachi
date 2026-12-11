package me.tbsten.katachi.test.docs

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

/** The breadcrumb of a Role page and the order of its sections. */
class RolePageBreadcrumbSpec : FreeSpec({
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

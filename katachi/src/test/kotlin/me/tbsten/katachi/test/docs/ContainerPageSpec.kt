package me.tbsten.katachi.test.docs

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

/**
 * What a group's `README.md` says. The root's is [RootPageSpec].
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class ContainerPageSpec : FreeSpec({
    "group の README" - {
        "見出しは title、リンク先は識別子になる" {
            val arch = architecture {
                "domain".group {
                    title = "ドメイン"
                    "UseCase".role {
                        title = "ユースケース"
                        summary = "各画面で発生するアプリ固有の1つの振る舞い"
                    }
                }
            }

            arch.page("domain/README.md") shouldBe
                """
                [Architecture](../README.md)

                # ドメイン

                | Role | Summary |
                |---|---|
                | [ユースケース](./UseCase.md) | 各画面で発生するアプリ固有の1つの振る舞い |
                """.trimIndent() + "\n"
        }

        "title が無ければ識別子がそのまま見出しになる" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            arch.page("domain/README.md") shouldContain "# domain"
        }

        "summary が無い役割の概要欄は空になる" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            arch.page("domain/README.md") shouldContain "| [UseCase](./UseCase.md) |  |"
        }

        "ネストした group は自分の README へのリンクとして並ぶ" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role { }
                    "model".group { title = "モデル" }
                }
            }

            arch.page("domain/README.md") shouldBe
                """
                [Architecture](../README.md)

                # domain

                | Role | Summary |
                |---|---|
                | [UseCase](./UseCase.md) |  |

                ## Groups

                - [モデル](./model/README.md)
                """.trimIndent() + "\n"
        }

        "表を壊す文字は書いたとおりに出さず、エスケープして出す" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        title = "a | b"
                        summary = "1行目\n2行目"
                    }
                }
            }

            arch.page("domain/README.md") shouldContain "| [a \\| b](./UseCase.md) | 1行目 2行目 |"
        }

        "documented = false の役割は一覧からも消える" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role { }
                    "Internal".role { documented = false }
                }
            }

            arch.page("domain/README.md") shouldNotContain "Internal"
        }
    }
})

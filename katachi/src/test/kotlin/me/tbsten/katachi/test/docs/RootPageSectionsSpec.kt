package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.Title
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

/** The group sections, the files at the root, and the title and description of the root page. */
class RootPageSectionsSpec : FreeSpec({
    "group の節" - {
        "見出しの次に group の summary、その次に役割が並ぶ" {
            val arch = architecture {
                "api".group {
                    title = "API"
                    summary = "HTTP に面するものを集めた層"
                    description = "これは group 自身の README にだけ出る。"
                    "Controller".role { summary = "HTTP のリクエストを1つ受け取る" }
                }
            }

            arch.rootReadme() shouldBe
                """
                # Architecture documentation

                ## Document map

                ### [API](./api/README.md)

                HTTP に面するものを集めた層

                - [Controller](./api/Controller.md)

                ## API

                HTTP に面するものを集めた層

                - [Controller](./api/Controller.md) ... HTTP のリクエストを1つ受け取る
                """.trimIndent() + "\n"
        }

        "summary の無い役割には区切りごと付かない" {
            val arch = architecture {
                "api".group {
                    "Controller".role { }
                    "KtorPlugin".role { summary = "横断的な設定" }
                }
            }

            arch.rootReadme() shouldNotContain "- [Controller](./api/Controller.md) ..."
        }

        "summary が複数行でも箇条書きは1行のまま" {
            val arch = architecture {
                "api".group { "Controller".role { summary = "1行目\n2行目" } }
            }

            withClue("改行がそのまま出ると、そこで箇条書きが終わってしまう") {
                arch.rootReadme() shouldContain "- [Controller](./api/Controller.md) ... 1行目 2行目"
            }
        }
    }

    "ルート直下の配置" - {
        "Document map の後ろ、group の節の前に出る" {
            val arch = architecture {
                "Changelog".role {
                    title = "変更履歴"
                    layout { "CHANGELOG.md".file() }
                }
                "domain".group {
                    title = "ドメイン"
                    "UseCase".role { }
                }
            }

            withClue("ツリーは配置の情報を持っていて、Document map はそれを持っていない") {
                arch.rootReadme() shouldBe
                    """
                    # Architecture documentation

                    ## Document map

                    - [変更履歴](./Changelog.md)

                    ### [ドメイン](./domain/README.md)

                    - [UseCase](./domain/UseCase.md)

                    ## Roles at the root

                    - [変更履歴](./Changelog.md)

                    ## Placement at the root

                    ```
                    CHANGELOG.md  変更履歴
                    ```

                    ## ドメイン

                    - [UseCase](./domain/UseCase.md)
                    """.trimIndent() + "\n"
            }
        }
    }

    "title と description" - {
        "書かなければ既定の見出しになり、本文は出ない" {
            val arch = architecture { "api".group { } }

            arch.rootReadme() shouldBe
                """
                # Architecture documentation

                ## Document map

                ### [api](./api/README.md)

                ## api
                """.trimIndent() + "\n"
        }

        "architecture { } に書けば見出しも本文も変わる" {
            val arch = architecture {
                title = "myapp"
                description = "このリポジトリの構成。"
            }

            arch.rootReadme() shouldBe
                """
                # myapp documentation

                このリポジトリの構成。
                """.trimIndent() + "\n"
        }

        "空文字は「書かなかった」と同じ扱いになる" {
            val arch = architecture {
                title = "  "
                description = ""
            }

            withClue("組み立てた結果たまたま空になったとき、見出しの無いページを求めてはいない") {
                arch.rootReadme() shouldBe "# Architecture documentation\n"
            }
        }

        "ルートの title は group や役割のものと同じ語" {
            val arch = architecture {
                title = "myapp"
                "api".group { title = "API" }
            }

            withClue("ルートだけ別の書き方だと、定義を読む人が覚えることが1つ増える") {
                arch[Title] shouldBe "myapp"
                arch.groups.single()[Title] shouldBe "API"
            }
        }
    }
})

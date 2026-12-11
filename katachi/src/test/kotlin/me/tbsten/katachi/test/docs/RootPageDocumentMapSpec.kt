package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

/** The Document map of the root page. */
class RootPageDocumentMapSpec : FreeSpec({
    "Document map" - {
        "group に属さない役割が無ければ、冒頭の箇条書きごと出ない" {
            val arch = architecture { "api".group { "Controller".role { } } }

            arch.rootReadme() shouldBe
                """
                # Architecture documentation

                ## Document map

                ### [api](./api/README.md)

                - [Controller](./api/Controller.md)

                ## api

                - [Controller](./api/Controller.md)
                """.trimIndent() + "\n"
        }

        "group が1つも無ければ見出しも group の節も出ない" {
            val arch = architecture { "Changelog".role { summary = "リリースごとの変更点" } }

            withClue("索引なので summary は書かない。名前だけを追えることのほうが役に立つ") {
                arch.rootReadme() shouldBe
                    """
                    # Architecture documentation

                    ## Document map

                    - [Changelog](./Changelog.md)

                    ## Roles at the root

                    - [Changelog](./Changelog.md) ... リリースごとの変更点
                    """.trimIndent() + "\n"
            }
        }

        "documented = false の役割も group も載らない" {
            val arch = architecture {
                "Changelog".role { }
                "Scratch".role { documented = false }
                "build".group { documented = false }
            }

            arch.rootReadme() shouldNotContain "Scratch"
            arch.rootReadme() shouldNotContain "build"
            arch.documents().keys.toList() shouldContainExactly listOf("README.md", "Changelog.md")
        }

        "ネストした group は1段深い見出しになり、group の節の中では ### になる" {
            val arch = architecture {
                "domain".group {
                    title = "ドメイン"
                    "UseCase".role { summary = "1つの振る舞い" }
                    "model".group {
                        title = "モデル"
                        "Entity".role { }
                    }
                }
            }

            arch.rootReadme() shouldBe
                """
                # Architecture documentation

                ## Document map

                ### [ドメイン](./domain/README.md)

                - [UseCase](./domain/UseCase.md)

                #### [モデル](./domain/model/README.md)

                - [Entity](./domain/model/Entity.md)

                ## ドメイン

                - [UseCase](./domain/UseCase.md) ... 1つの振る舞い

                ### モデル

                - [Entity](./domain/model/Entity.md)
                """.trimIndent() + "\n"
        }

        "###### を超える深さは見出しを増やさず、箇条書きの入れ子になる" {
            val arch = architecture {
                "a".group { "b".group { "c".group { "d".group { "e".group { "Deep".role { } } } } } }
            }

            withClue("####### は見出しではなく、ただのハッシュ7個として出てしまう") {
                arch.rootReadme() shouldBe
                    """
                    # Architecture documentation

                    ## Document map

                    ### [a](./a/README.md)

                    #### [b](./a/b/README.md)

                    ##### [c](./a/b/c/README.md)

                    ###### [d](./a/b/c/d/README.md)

                    - [e](./a/b/c/d/e/README.md)
                      - [Deep](./a/b/c/d/e/Deep.md)

                    ## a

                    ### b

                    #### c

                    ##### d

                    ###### e

                    - [Deep](./a/b/c/d/e/Deep.md)
                    """.trimIndent() + "\n"
            }
        }
    }
})

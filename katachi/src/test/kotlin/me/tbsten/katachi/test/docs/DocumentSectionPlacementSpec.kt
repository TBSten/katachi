package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.docs.KatachiBrokenDocumentLinkException
import me.tbsten.katachi.dsl.MetadataScope
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.documentSection

/** The sections this spec's definitions write, declared the way a user declares them. */
private val TestPolicy = documentSection("テスト方針")

private var MetadataScope.testPolicy by TestPolicy

/** Where a document section can be written and where it appears, and its links being checked. */
class DocumentSectionPlacementSpec : FreeSpec({
    "group と役割の両方に書ける" {
        val arch = architecture {
            "api".group {
                testPolicy = "グループ全体の方針。"
                "Controller".role { testPolicy = "この役割だけの方針。" }
            }
        }

        arch.page("api/README.md") shouldContain "グループ全体の方針。"
        arch.page("api/Controller.md") shouldContain "この役割だけの方針。"
        withClue("group に書いた節が配下の役割のページに混ざらない") {
            arch.page("api/Controller.md") shouldNotContain "グループ全体の方針。"
        }
    }

    "ルートの README にも、katachi が組み立てた節すべての後ろに出る" {
        val arch = architecture {
            testPolicy = "リポジトリ全体の方針。"
            "api".group { }
        }

        arch.page("README.md") shouldBe
            """
            # Architecture documentation

            ## Document map

            ### [api](./api/README.md)

            ## api

            ## テスト方針

            リポジトリ全体の方針。
            """.trimIndent() + "\n"
    }

    "節の本文もリンク切れ検査に掛かる" - {
        "解決しない相対リンクを書くと落ちる" {
            val arch = architecture {
                "api".group {
                    testPolicy = "[存在しないページ](./Nope.md) を見ること。"
                    "Controller".role { }
                }
            }

            val thrown = shouldThrow<KatachiBrokenDocumentLinkException> { arch.documents() }

            thrown.message.orEmpty() shouldContain "./Nope.md"
        }

        "実在するページを指す相対リンクは通る" {
            val arch = architecture {
                "api".group {
                    testPolicy = "[Controller](./Controller.md) を見ること。"
                    "Controller".role { }
                }
            }

            arch.page("api/README.md") shouldContain "[Controller](./Controller.md)"
        }
    }
})

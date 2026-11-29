package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.docs.KatachiBrokenDocumentLinkException
import me.tbsten.katachi.docs.internal.checkDocumentLinks
import me.tbsten.katachi.dsl.title

/**
 * The last step of generating documentation: every relative link lands on a page that exists.
 *
 * Half of the specs below hand [checkDocumentLinks] a map built by hand rather than by a
 * definition. That is deliberate — the resolution has to work for any two positions, and a
 * definition can only produce the positions katachi happens to write links between today.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class LinkCheckSpec : FreeSpec({
    "相対パスの解決" - {
        "同じディレクトリのページへのリンクが解決できる" {
            shouldNotThrowAny {
                checkDocumentLinks(
                    mapOf(
                        "domain/README.md" to "[ユースケース](./UseCase.md)",
                        "domain/UseCase.md" to "",
                    ),
                )
            }
        }

        "子の group へ降りるリンクが解決できる" {
            shouldNotThrowAny {
                checkDocumentLinks(
                    mapOf(
                        "domain/README.md" to "[モデル](./model/README.md)",
                        "domain/model/README.md" to "",
                    ),
                )
            }
        }

        "ネストした group から親へ登るリンクが解決できる" {
            shouldNotThrowAny {
                checkDocumentLinks(
                    mapOf(
                        "domain/model/README.md" to "[ドメイン](../README.md)",
                        "domain/README.md" to "",
                    ),
                )
            }
        }

        "ネストした group から兄弟の group へのリンクが解決できる" {
            withClue("深さ2から深さ1へ登って降りるので、固定の ./ でも ../ でも書けない") {
                shouldNotThrowAny {
                    checkDocumentLinks(
                        mapOf(
                            "domain/model/README.md" to "[データ](../../data/README.md)",
                            "data/README.md" to "",
                        ),
                    )
                }
            }
        }

        "深さが違えば同じページを指すリンクの書き方も変わる" {
            withClue("どちらも README.md を指しているのに、段数が違う") {
                shouldNotThrowAny {
                    checkDocumentLinks(
                        mapOf(
                            "README.md" to "",
                            "domain/README.md" to "[ルート](../README.md)",
                            "domain/model/README.md" to "[ルート](../../README.md)",
                        ),
                    )
                }
            }
        }

        "./ が無い相対パスも解決する" {
            shouldNotThrowAny {
                checkDocumentLinks(
                    mapOf(
                        "domain/README.md" to "[ユースケース](UseCase.md)",
                        "domain/UseCase.md" to "",
                    ),
                )
            }
        }

        "アンカーは落としてからページを探す" {
            shouldNotThrowAny {
                checkDocumentLinks(
                    mapOf(
                        "domain/README.md" to "[Placement](./UseCase.md#placement)",
                        "domain/UseCase.md" to "",
                    ),
                )
            }
        }

        "出力ルートより上に出るリンクは解決できない" {
            val exception = shouldThrow<KatachiBrokenDocumentLinkException> {
                checkDocumentLinks(mapOf("README.md" to "[外](../outside.md)"))
            }

            exception.links.single().resolved shouldBe null
            exception.message.orEmpty() shouldContain "-> outside the output root"
        }
    }

    "検査しないもの" - {
        "外部 URL は見ない" {
            shouldNotThrowAny {
                checkDocumentLinks(
                    mapOf(
                        "README.md" to "[katachi](https://github.com/TBSten/katachi) " +
                            "[問い合わせ](mailto:someone@example.com) " +
                            "[CDN](//example.com/style.css)",
                    ),
                )
            }
        }

        "ページ内アンカーは見ない" {
            withClue("見出しは利用者の title から出るので、katachi が約束できるものではない") {
                shouldNotThrowAny { checkDocumentLinks(mapOf("README.md" to "[Placement](#placement)")) }
            }
        }

        "サイトルートからの絶対パスは見ない" {
            shouldNotThrowAny { checkDocumentLinks(mapOf("README.md" to "[規約](/docs/CONTRIBUTING.md)")) }
        }

        "コードフェンスの中は走査しない" {
            withClue("配置ツリーはフェンスの中にあり、パスはリンクの材料と同じ文字でできている") {
                shouldNotThrowAny {
                    checkDocumentLinks(
                        mapOf(
                            "README.md" to "```\n[これはリンクではない](./missing.md)\n```",
                        ),
                    )
                }
            }
        }

        "フェンスが閉じたあとのリンクは走査する" {
            val exception = shouldThrow<KatachiBrokenDocumentLinkException> {
                checkDocumentLinks(mapOf("README.md" to "```\ntree\n```\n\n[外](./missing.md)"))
            }

            exception.links.single().target shouldBe "./missing.md"
        }

        "インラインコードの中は走査しない" {
            shouldNotThrowAny {
                checkDocumentLinks(mapOf("README.md" to "書き方は `[名前](./Role.md)` のようになる"))
            }
        }
    }
})

package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.title

/**
 * Which pages a definition produces, and where they land.
 *
 * What is *on* a page is [ContainerPageSpec]'s and [RolePageSpec]'s.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class RoleReferenceSpec : FreeSpec({
    "出力の構造" - {
        "group がディレクトリ、役割が識別子のファイルになる" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role { }
                    "Repository".role { }
                }
            }

            arch.documents().keys.toList() shouldContainExactly listOf(
                "README.md",
                "domain/README.md",
                "domain/UseCase.md",
                "domain/Repository.md",
            )
        }

        "ネストした group はそのままディレクトリのネストになる" {
            val arch = architecture {
                "domain".group {
                    "model".group {
                        "Entity".role { }
                    }
                }
            }

            arch.documents().keys.toList() shouldContainExactly listOf(
                "README.md",
                "domain/README.md",
                "domain/model/README.md",
                "domain/model/Entity.md",
            )
        }

        "group に属さない役割は出力ルートの直下に出る" {
            val arch = architecture {
                "Changelog".role { }
                "domain".group { "UseCase".role { } }
            }

            arch.documents().keys.toList() shouldContainExactly listOf(
                "README.md",
                "Changelog.md",
                "domain/README.md",
                "domain/UseCase.md",
            )
        }

        "ファイル名は識別子で、title を変えても変わらない" {
            val arch = architecture {
                "domain".group {
                    title = "ドメイン"
                    "UseCase".role { title = "ユースケース" }
                }
            }

            arch.documents().keys.toList() shouldContainExactly listOf(
                "README.md",
                "domain/README.md",
                "domain/UseCase.md",
            )
        }
    }

    "documented = false" - {
        "指定した役割のページが生成されない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role { }
                    "Internal".role { documented = false }
                }
            }

            arch.documents().keys.toList() shouldContainExactly listOf(
                "README.md",
                "domain/README.md",
                "domain/UseCase.md",
            )
        }

        "指定した group は README も中の役割のページも持たない" {
            val arch = architecture {
                "build".group {
                    documented = false
                    "GradleModule".role { }
                }
                "domain".group { "UseCase".role { } }
            }

            arch.documents().keys.toList() shouldContainExactly listOf(
                "README.md",
                "domain/README.md",
                "domain/UseCase.md",
            )
        }

        "指定した group の中にネストした group も出ない" {
            val arch = architecture {
                "build".group {
                    documented = false
                    "logic".group { "Convention".role { } }
                }
            }

            arch.documents().keys.toList() shouldContainExactly listOf("README.md")
        }

        "ルート README の Document map からも外れる" {
            val arch = architecture {
                "build".group { documented = false }
                "domain".group { }
            }

            withClue("ページが無い group へのリンクは、出た瞬間にリンク切れになる") {
                arch.page("README.md") shouldBe
                    """
                    # Architecture documentation

                    ## Document map

                    ### [domain](./domain/README.md)

                    ## domain
                    """.trimIndent() + "\n"
            }
        }
    }
})

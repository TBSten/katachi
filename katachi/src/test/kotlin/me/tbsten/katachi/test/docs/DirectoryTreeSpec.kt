package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.title

/** The heading the tree is written under, which is also how a spec asks whether it is there. */
private const val TREE_HEADING: String = "## Placement in this group"

/** The tree of one page, without its heading and fence — which is what the specs above compare. */
private fun Architecture.tree(path: String, heading: String = TREE_HEADING): String {
    val page = page(path)
    val opening = "$heading\n\n```\n"
    withClue("配置のツリーが無い:\n$page") { page shouldContain opening }
    return page.substringAfter(opening).substringBefore("\n```")
}

/**
 * The `## Placement in this group` tree: the group's `layout` read along the other axis.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class DirectoryTreeSpec : FreeSpec({
    "ツリーの見た目" - {
        "ネストしたディレクトリが木になり、役割一覧表とグループ一覧の間に入る" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        title = "ユースケース"
                        layout {
                            "core/domain" {
                                mainSourceSet / kotlin / "com/example/core/domain" / "useCase" / "*UseCase".ktFile()
                            }
                        }
                    }
                    "Repository".role {
                        title = "リポジトリ"
                        layout {
                            "core/domain" {
                                mainSourceSet / kotlin / "com/example/core/domain" / "repository" / "*Repository".ktFile()
                            }
                        }
                    }
                    "model".group { title = "モデル" }
                }
            }

            arch.page("domain/README.md") shouldBe
                """
                [Architecture](../README.md)

                # domain

                | Role | Summary |
                |---|---|
                | [ユースケース](./UseCase.md) |  |
                | [リポジトリ](./Repository.md) |  |

                ## Placement in this group

                ```
                core/domain/src/main/kotlin/com/example/core/domain/
                  useCase/*UseCase.kt        ユースケース
                  repository/*Repository.kt  リポジトリ
                ```

                ## Groups

                - [モデル](./model/README.md)
                """.trimIndent() + "\n"
        }

        "役割名はリンクにしない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        title = "ユースケース"
                        layout { "core/domain" { mainSourceSet / kotlin / "*UseCase".ktFile() } }
                    }
                }
            }

            withClue("コードブロックの中ではリンクが効かない。役割へのリンクはすぐ上の一覧表が持っている") {
                arch.tree("domain/README.md") shouldNotContain "]("
            }
            arch.page("domain/README.md") shouldContain "[ユースケース](./UseCase.md)"
        }
    }

    "パスの出し方" - {
        "宣言はルートからのパスで出る" {
            val arch = architecture {
                "tool".group {
                    "Script".role {
                        title = "スクリプト"
                        layout { "scripts" / "*.sh".file() }
                    }
                }
            }

            arch.tree("tool/README.md") shouldBe
                """
                scripts/*.sh  スクリプト
                """.trimIndent()
        }

        "ignore() と anyFile() も、役割ページの表と同じくフルパスで出る" {
            val arch = architecture {
                "app".group {
                    "Resource".role {
                        title = "リソース"
                        layout {
                            "app" {
                                mainSourceSet {
                                    "res".ignore()
                                    "assets" { anyFile() }
                                }
                            }
                        }
                    }
                }
            }

            arch.tree("app/README.md") shouldBe
                """
                app/src/main/
                  res/     リソース
                  assets/  リソース
                """.trimIndent()
        }
    }
})

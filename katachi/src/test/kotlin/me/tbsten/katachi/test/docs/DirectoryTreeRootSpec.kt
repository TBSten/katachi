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

/** The same, on the root's own README, which is not a group and does not say it is one. */
private const val ROOT_TREE_HEADING: String = "## Placement at the root"

/** The tree of one page, without its heading and fence — which is what the specs above compare. */
private fun Architecture.tree(path: String, heading: String = TREE_HEADING): String {
    val page = page(path)
    val opening = "$heading\n\n```\n"
    withClue("配置のツリーが無い:\n$page") { page shouldContain opening }
    return page.substringAfter(opening).substringBefore("\n```")
}

/** The directory tree on the root README: only the Roles written directly under `architecture { }`. */
class DirectoryTreeRootSpec : FreeSpec({
    "ルートの README" - {
        "ルートの README には architecture { } 直下の役割の配置が出る" {
            val arch = architecture {
                "Changelog".role {
                    title = "変更履歴"
                    layout { "CHANGELOG.md".file() }
                }
                "domain".group { title = "ドメイン" }
            }

            withClue("group に属さない役割の配置は、ここに出さなければどのツリーにも出ない") {
                arch.page("README.md") shouldBe
                    """
                    # Architecture documentation

                    ## Document map

                    - [変更履歴](./Changelog.md)

                    ### [ドメイン](./domain/README.md)

                    ## Roles at the root

                    - [変更履歴](./Changelog.md)

                    ## Placement at the root

                    ```
                    CHANGELOG.md  変更履歴
                    ```

                    ## ドメイン
                    """.trimIndent() + "\n"
            }
        }

        "ルートのツリーには group の中の役割の配置が出ない" {
            val arch = architecture {
                "Changelog".role { layout { "CHANGELOG.md".file() } }
                "domain".group {
                    "UseCase".role {
                        layout { "core/domain" { mainSourceSet / kotlin / "*UseCase".ktFile() } }
                    }
                }
            }

            withClue("group を横断するツリーは、どの group の話なのか読み手に分からない") {
                arch.tree("README.md", ROOT_TREE_HEADING) shouldBe "CHANGELOG.md  Changelog"
            }
        }

        "ルート直下に役割が無ければ節ごと出ない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout { "core/domain" { mainSourceSet / kotlin / "*UseCase".ktFile() } }
                    }
                }
            }

            arch.page("README.md") shouldNotContain ROOT_TREE_HEADING
        }
    }
})

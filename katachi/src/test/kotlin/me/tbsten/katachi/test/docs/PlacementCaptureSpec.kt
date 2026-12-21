package me.tbsten.katachi.test.docs

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.pascalCase
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile

/** The body rows of the page's placement table, without its header. */
private fun Architecture.placementRows(path: String): List<String> =
    page(path)
        .lines()
        .dropWhile { it != "|---|---|---|" && it != "|---|---|" }
        .drop(1)
        .takeWhile { it.startsWith("|") }

/** Capture names in the placement table, and what the table leaves out. */
class PlacementCaptureSpec : FreeSpec({
    "capture の名前" - {
        "名前の付いた * は <名前> で出る" {
            val arch = architecture {
                "feature".group {
                    "Screen".role {
                        layout {
                            "feature" / capture("feature") / "src/main/kotlin" / "${capture("name")}Screen".ktFile()
                        }
                    }
                }
            }

            arch.placementRows("feature/Screen.md") shouldContainExactly listOf(
                "| `feature/<feature>/src/main/kotlin/<name>Screen.kt` |  |",
            )
        }

        "名前のない * はそのまま出る" {
            val arch = architecture {
                "feature".group {
                    "Screen".role {
                        layout { "feature" / capture("feature") / "src/main/kotlin" / "*Screen".ktFile() }
                    }
                }
            }

            arch.placementRows("feature/Screen.md") shouldContainExactly listOf(
                "| `feature/<feature>/src/main/kotlin/*Screen.kt` |  |",
            )
        }

        "1 つの文字列に書いた capture の名前も <名前> で出る（ktFileContent のガイドの書き方）" {
            val arch = architecture {
                "feature".group {
                    "ViewModel".role {
                        layout {
                            "feature/${capture("feature")}/src/main/kotlin/**/*ViewModel".ktFile()
                        }
                    }
                }
            }

            arch.placementRows("feature/ViewModel.md") shouldContainExactly listOf(
                "| `feature/<feature>/src/main/kotlin/**/*ViewModel.kt` |  |",
            )
        }

        "派生した名前は <名前.変換> で出る" {
            val arch = architecture {
                "api".group {
                    "Controller".role {
                        layout {
                            "controller" / capture("resource") / "${capture("resource").pascalCase}Controller".ktFile()
                        }
                    }
                }
            }

            arch.placementRows("api/Controller.md") shouldContainExactly listOf(
                "| `controller/<resource>/<resource.pascalCase>Controller.kt` |  |",
            )
        }
    }

    "表に出さないもの" - {

        "宣言の途中にあるだけのディレクトリは行にならない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "core/domain" { mainSourceSet / kotlin / "useCase" / "*UseCase".ktFile() }
                        }
                    }
                }
            }

            arch.placementRows("domain/UseCase.md").size shouldBe 1
        }

        "layout { } が空なら## Placement の節ごと出ない" {
            val arch = architecture { "domain".group { "UseCase".role { } } }

            arch.page("domain/UseCase.md") shouldNotContain "## Placement"
        }
    }
})

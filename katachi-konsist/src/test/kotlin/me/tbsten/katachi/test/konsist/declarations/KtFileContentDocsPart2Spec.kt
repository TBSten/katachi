package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** Continues [KtFileContentDocsSpec]. */
class KtFileContentDocsPart2Spec : FreeSpec({
    "例が無く、プロジェクトに当たるファイルも無ければ Sample.kt で表にし、そう書く" {
        val page = rolePageOf {
            "Repository".role {
                layout { "data" / "*Repository".ktFile() }
                ktFileContent { required(`interface`, fileName) }
            }
        }.getValue("Repository.md")

        page shouldContain "Example: none. The tables are shown for a file named `Sample.kt`; add example(...) to the role to show a real one."
        page shouldContain "| `interface Sample` | required |"
    }

    "例が無ければ、プロジェクトの最初のファイルで、その capture の値で表にする" {
        val page = rolePageOf(
            "feature/settings/SettingsViewModel.kt" to "package x\n\nclass SettingsViewModel\n",
        ) {
            "ViewModel".role {
                layout { "feature" / capture("feature") / "*ViewModel".ktFile() }
                ktFileContent { `package`("com.example.${captureValue("feature")}") }
            }
        }.getValue("ViewModel.md")

        page shouldContain "Example: `SettingsViewModel.kt`"
        page shouldContain "| `com.example.settings` |"
    }

    "例の値で利用者のブロックが落ちたら、表の代わりにそう書いて生成は続ける" {
        val page = rolePageOf {
            "Screen".role {
                example("Home")
                layout { "ui" / "*".ktFile() }
                ktFileContent { allow(`class`, fileName.substring(10)) }
            }
        }.getValue("Screen.md")

        page shouldContain """
            ## Kotlin file content

            Example: `Home.kt`

            The rules could not be shown for this example: java.lang.StringIndexOutOfBoundsException:
        """.trimIndent()
    }

    "ワイルドカードのモジュールキーの中の ktFileContent も、節は 1 つ" {
        val page = rolePageOf(
            "feature/home/build.gradle.kts" to "",
            "feature/settings/build.gradle.kts" to "",
        ) {
            "Screen".role {
                example("HomeScreen")
                layout {
                    "feature/*" {
                        "build.gradle.kts".file()
                        mainSourceSet / kotlin / "*Screen".ktFile()
                        ktFileContent { required(`class`, fileName) }
                    }
                }
            }
        }.getValue("Screen.md")

        page.split("## Kotlin file content").size shouldBe 2
    }

    "セルの | はエスケープし、バッククオートを含むコードは 2 つで囲む" {
        val page = rolePageOf {
            "Screen".role {
                example("Home")
                layout { "ui" / "*".ktFile() }
                ktFileContent { required(`val`, "`a|b`") }
            }
        }.getValue("Screen.md")

        page shouldContain "| `` val `a\\|b` `` | required |"
    }

    "not. の行しか無い種類の表には、残りが許されないことを最後の行に出す" {
        val page = rolePageOf {
            "Screen".role {
                example("HomeScreen")
                layout { "src" / "*Screen".ktFile() }
                ktFileContent {
                    not.`package`("com.example.legacy.**")
                    not.`import`("android.**")
                    not.allow(`class`, "*Impl")
                }
            }
        }.getValue("Screen.md")

        page shouldContain """
            | Package |
            |---|
            | `com.example.legacy.**` (not allowed) |
            | (anything else) (not allowed) |

            | Import | |
            |---|---|
            | `android.**` | not allowed |
            | (anything else) | not allowed |

            | Declaration | |
            |---|---|
            | `class *Impl` | not allowed |
            | (anything else) | not allowed |
        """.trimIndent()
    }

    "enum の項目・init・ファイル注釈・actualsIn も表に出す" {
        val page = rolePageOf {
            "Platform".role {
                example("Platform")
                layout { "src" / "*".ktFile() }
                ktFileContent {
                    `package`("com.example")
                    fileAnnotation("Suppress(*)")
                    not.fileAnnotation("JvmName")
                    actualsIn("androidMain", "iosMain")
                    allow(enum, `class`, "Color") { allow(entry, "*") }
                    allow(`class`, "Session") {
                        allow(init)
                        allow(private, constructor)("token: String")
                    }
                }
            }
        }.getValue("Platform.md")

        page shouldContain """
            | File annotation | |
            |---|---|
            | `@file:Suppress(*)` | optional |
            | `@file:JvmName` | not allowed |

            Each `expect` declaration needs an `actual` one in: `androidMain`, `iosMain`
        """.trimIndent()
        page shouldContain """
            ### Members of `enum class Color`

            | Member | |
            |---|---|
            | `entry *` | optional |
        """.trimIndent()
        page shouldContain """
            | Member | |
            |---|---|
            | `init` | optional |
            | `private constructor(token: String)` | optional |
        """.trimIndent()
    }
})

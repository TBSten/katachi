package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** What the generated ktFileContent table shows: one section per wildcard module key, escaped cells, not.-only kinds, enum entries, init, file annotations and actualsIn. */
class KtFileContentDocsTableSpec : FreeSpec({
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

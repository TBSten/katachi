package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** Which file the generated ktFileContent table is drawn from when the Role has no example, and what it says when the user's block fails on it. */
class KtFileContentDocsSampleSourceSpec : FreeSpec({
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
})

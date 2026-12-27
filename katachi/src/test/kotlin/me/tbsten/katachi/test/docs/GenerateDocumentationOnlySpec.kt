package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import java.io.File
import me.tbsten.katachi.docs.DocumentationFormat
import me.tbsten.katachi.docs.DocumentationMode
import me.tbsten.katachi.docs.GenerateDocumentation
import me.tbsten.katachi.docs.KatachiStaleDocumentationException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.processor.decodeFromStringMap

/**
 * [GenerateDocumentation.Args.only]: which pages an entry stands for, and what happens to the
 * pages left out.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class GenerateDocumentationOnlySpec : FreeSpec({
    "--arg" - {
        "only=a,b がカンマで分かれたリストになる" {
            decodeFromStringMap(GenerateDocumentation.argsSerializer, mapOf("only" to "App.Feature.**,Domain")) shouldBe
                GenerateDocumentation.Args(only = listOf("App.Feature.**", "Domain"))
        }

        "渡さなければ空のまま（全部のページ）" {
            GenerateDocumentation.Args().only.shouldBeEmpty()
        }
    }

    "書かれるページ" - {
        "Role の名前は、その Role のページだけ" {
            writtenBy("App.Feature.Screen") shouldContainExactly listOf("App/Feature/Screen.md")
        }

        "Group の名前は、その Group のページだけで、中の Role のページは書かない" {
            writtenBy("App.Feature") shouldContainExactly listOf("App/Feature/README.md")
        }

        "Group.** は、その Group と配下の全部。入れ子の Group も含む" {
            writtenBy("App.Feature.**") shouldContainExactly listOf(
                "App/Feature/README.md",
                "App/Feature/Screen.md",
                "App/Feature/ViewModel.md",
                "App/Feature/parts/Button.md",
                "App/Feature/parts/README.md",
            )
        }

        "いくつか書くと、足し合わせになる" {
            writtenBy("App.Feature.parts.**", "App.Feature.Screen", "Domain") shouldContainExactly listOf(
                "App/Feature/Screen.md",
                "App/Feature/parts/Button.md",
                "App/Feature/parts/README.md",
                "Domain/README.md",
            )
        }

        "* は 1 段だけを指す" {
            writtenBy("App.Feature.*") shouldContainExactly listOf(
                "App/Feature/Screen.md",
                "App/Feature/ViewModel.md",
                "App/Feature/parts/README.md",
            )
        }

        "Group に入っていない Role も名前で指せる" {
            writtenBy("Entry") shouldContainExactly listOf("Entry.md")
        }

        "Html でも同じ指定が使える" {
            withTempDirectory { output ->
                selectionArchitecture.runDocs(output, "App.Feature", "Entry", format = DocumentationFormat.Html)

                output.relativeFilePaths() shouldContainExactly listOf("App/Feature/README.html", "Entry.html")
            }
        }

        "Json の 1 つのファイルには、選んだ Group と Role だけが入る" {
            withTempDirectory { output ->
                selectionArchitecture.runDocs(output, "App.Feature", "Entry", format = DocumentationFormat.Json)

                output.relativeFilePaths() shouldContainExactly listOf("architecture.json")
                Regex("\"qualifiedName\": \"([^\"]+)\"").findAll(File(output, "architecture.json").readText())
                    .map { it.groupValues[1] }.toList() shouldContainExactly listOf("App.Feature", "Entry")
            }
        }
    }

    "選ばなかったページ" - {
        "すでにあるページは書き直しも削除もしない" {
            withTempDirectory { output ->
                selectionArchitecture.runDocs(output)
                val before = output.relativeFilePaths()
                File(output, "Domain/UseCase.md").writeText("edited")
                File(output, "App/Feature/Screen.md").writeText("edited")

                selectionArchitecture.runDocs(output, "App.Feature.Screen")

                output.relativeFilePaths() shouldContainExactly before
                File(output, "Domain/UseCase.md").readText() shouldBe "edited"
                File(output, "App/Feature/Screen.md").readText() shouldBe
                    selectionArchitecture.page("App/Feature/Screen.md")
            }
        }

        "定義から無くなったページは、いつもどおり消える" {
            withTempDirectory { output ->
                architecture { "Domain".group { "Gone".role { } } }.runDocs(output)

                selectionArchitecture.runDocs(output, "App.Feature.Screen")

                output.relativeFilePaths() shouldContainExactly
                    listOf("App/Feature/Screen.md", "Domain/README.md", "README.md")
            }
        }
    }

    "Check" - {
        "選んだページだけを比べ、ほかのページが古くても落ちない" {
            withTempDirectory { output ->
                selectionArchitecture.runDocs(output)
                File(output, "Domain/UseCase.md").writeText("old")

                selectionArchitecture.runDocs(output, "App.**", mode = DocumentationMode.Check)
            }
        }

        "選んだページが古ければ、そのページだけを差分に出す" {
            withTempDirectory { output ->
                selectionArchitecture.runDocs(output)
                File(output, "Domain/UseCase.md").writeText("old")
                File(output, "App/Feature/Screen.md").writeText("old")

                val stale = shouldThrow<KatachiStaleDocumentationException> {
                    selectionArchitecture.runDocs(output, "App.**", mode = DocumentationMode.Check)
                }

                stale.different shouldContainExactly listOf("App/Feature/Screen.md")
                stale.missing.shouldBeEmpty()
                stale.extra.shouldBeEmpty()
            }
        }
    }

    "ログ" - {
        "しぼったときは、全部で何ページのうちの何ページかを出す" {
            withTempDirectory { output ->
                selectionArchitecture.runDocs(output, "App.Feature.Screen").first() shouldStartWith "Writing 1 of 11 pages to "
            }
        }

        "しぼらなければ、今までどおりページ数だけ" {
            withTempDirectory { output ->
                selectionArchitecture.runDocs(output).first() shouldStartWith "Writing 11 pages to "
            }
        }
    }
})

/** The paths a run of [selectionArchitecture] with these entries leaves in an empty directory. */
private fun writtenBy(vararg only: String): List<String> = withTempDirectory { output ->
    selectionArchitecture.runDocs(output, *only)
    output.relativeFilePaths()
}

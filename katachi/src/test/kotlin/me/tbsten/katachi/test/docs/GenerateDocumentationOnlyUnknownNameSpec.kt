package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.docs.KatachiUnknownDocumentationNameException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.documented

/**
 * An entry of [me.tbsten.katachi.docs.GenerateDocumentation.Args.only] that no page answers to:
 * the run fails, says which names there are, and writes nothing.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class GenerateDocumentationOnlyUnknownNameSpec : FreeSpec({
    "どのページも指さない名前" - {
        "落ちて、書ける名前を並べる。ディレクトリには何も書かない" {
            withTempDirectory { output ->
                val failure = shouldThrow<KatachiUnknownDocumentationNameException> {
                    selectionArchitecture.runDocs(output, "Entry", "App.Feature.Scren")
                }

                failure.entry shouldBe "App.Feature.Scren"
                failure.message shouldContain "App.Feature.Scren"
                failure.message shouldContain "App.Feature.Screen"
                output.relativeFilePaths().shouldBeEmpty()
            }
        }

        "documented = false の Role と Group は、ページが無いので指せない" {
            val arch = architecture {
                "Hidden".role { documented = false }
                "Internal".group {
                    documented = false
                    "Helper".role { }
                }
                "Shown".role { }
            }

            withTempDirectory { output ->
                listOf("Hidden", "Internal", "Internal.**", "Internal.Helper").forEach { entry ->
                    withClue(entry) {
                        shouldThrow<KatachiUnknownDocumentationNameException> { arch.runDocs(output, entry) }
                            .knownNames shouldContainExactly listOf("Shown")
                    }
                }
            }
        }

        "空の項目（only=App, のような書き損じ）も落ちる" {
            withTempDirectory { output ->
                shouldThrow<KatachiUnknownDocumentationNameException> {
                    selectionArchitecture.runDocs(output, "App", "")
                }.entry shouldBe ""
            }
        }
    }
})

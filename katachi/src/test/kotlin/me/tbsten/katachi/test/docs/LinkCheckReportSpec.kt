package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.docs.KatachiBrokenDocumentLinkException
import me.tbsten.katachi.docs.internal.checkDocumentLinks
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.title

/** What separates a path from the role names on the same line of the placement tree. */
private val COLUMN_GAP = Regex(" {2,}")

/** How broken links are reported, and the links of the generated documentation. */
class LinkCheckReportSpec : FreeSpec({
    "リンク切れの報告" - {
        "リンク元・リンク先・件数がメッセージに出る" {
            val exception = shouldThrow<KatachiBrokenDocumentLinkException> {
                checkDocumentLinks(mapOf("domain/README.md" to "[ユースケース](./UseCase.md)"))
            }

            exception.message.orEmpty() shouldContain
                "1 documentation link points at a page katachi did not generate."
            exception.message.orEmpty() shouldContain
                "domain/README.md: [ユースケース](./UseCase.md) -> domain/UseCase.md"
        }

        "複数のリンク切れが1つの例外にまとまる" {
            val exception = shouldThrow<KatachiBrokenDocumentLinkException> {
                checkDocumentLinks(
                    mapOf(
                        "README.md" to "[あ](./a.md) と [い](./b.md)",
                        "domain/README.md" to "[う](./c.md)",
                    ),
                )
            }

            withClue("1件ずつ落ちると、直すのに生成を3回やり直すことになる") {
                exception.links.map { it.resolved } shouldContainExactly
                    listOf("a.md", "b.md", "domain/c.md")
            }
            exception.message.orEmpty() shouldContain
                "3 documentation links point at pages katachi did not generate."
        }

        "リンク元とリンクテキストがそのまま読める" {
            val exception = shouldThrow<KatachiBrokenDocumentLinkException> {
                checkDocumentLinks(mapOf("domain/model/README.md" to "[ドメイン](../README.md)"))
            }

            val link = exception.links.single()
            link.source shouldBe "domain/model/README.md"
            link.text shouldBe "ドメイン"
            link.target shouldBe "../README.md"
            link.resolved shouldBe "domain/README.md"
        }
    }

    "生成したドキュメント" - {
        "ネストした group を含む定義でも1件も検出されない" {
            val arch = architecture {
                "Changelog".role { title = "変更履歴" }
                "domain".group {
                    title = "ドメイン"
                    "UseCase".role { title = "ユースケース" }
                    "model".group {
                        title = "モデル"
                        "Entity".role { title = "エンティティ" }
                    }
                }
                "data".group { "Repository".role { } }
            }

            withClue("正常な定義で1件でも出るなら、それは検査のほうが間違っている") {
                shouldNotThrowAny { arch.documents() }
            }
        }

        "documented = false の group へのリンクは生成されない" {
            val arch = architecture {
                "build".group {
                    documented = false
                    "Convention".role { }
                }
                "domain".group { }
            }

            withClue("ページの無い group を一覧に出したら、その瞬間にリンク切れになる") {
                shouldNotThrowAny { arch.documents() }
            }
        }

        "description に書いた相対リンクもリンク切れとして報告される" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role { description = "詳しくは [規約](../CONTRIBUTING.md) を読む。" }
                }
            }

            val exception = shouldThrow<KatachiBrokenDocumentLinkException> { arch.documents() }

            exception.links.single().source shouldBe "domain/UseCase.md"
            exception.message.orEmpty() shouldContain "written by hand in a role's `description`"
        }

        "ツリーに出る役割は、すぐ上の表にもリンクとして出る" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        title = "ユースケース"
                        layout { "core/domain" { mainSourceSet / kotlin / "*UseCase".ktFile() } }
                    }
                    "Repository".role {
                        title = "リポジトリ"
                        layout { "core/domain" { mainSourceSet / kotlin / "*Repository".ktFile() } }
                    }
                }
            }

            val page = arch.page("domain/README.md")
            val namesInTree = page.substringAfter("```\n").substringBefore("\n```")
                .lines()
                .mapNotNull { it.trim().split(COLUMN_GAP).getOrNull(1) }

            namesInTree shouldContainExactly listOf("ユースケース", "リポジトリ")
            for (name in namesInTree) {
                withClue("ツリーの役割名はリンクではないので、辿る手段は上の表のリンクしかない") {
                    page shouldContain "[$name](./"
                }
            }
        }

        "検査はファイルシステムを1度も読まない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout { "core/domain" { mainSourceSet / kotlin / "*UseCase".ktFile() } }
                    }
                }
            }

            withClue("読んだら ForbiddenFileSystem が投げるので、通ること自体が証拠になる") {
                arch.documents().keys.size shouldBe 3
            }
        }
    }
})

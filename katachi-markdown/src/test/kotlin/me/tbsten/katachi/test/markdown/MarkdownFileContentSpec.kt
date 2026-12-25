@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.markdown

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.dsl.KatachiDuplicateFileConstraintNameException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.markdown.markdownFile
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.markdown.MarkdownFileContentScope
import me.tbsten.katachi.markdown.markdownFileContent
import me.tbsten.katachi.markdown.mdFileContent
import me.tbsten.katachi.test.fixture.fixtureProject

/**
 * `markdownFileContent { }` end to end, on a real fixture project.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.markdown.test` にしてはいけない。
 * captureDeclarationSite() が自分のフレームを読み飛ばし、宣言位置が kotest 内部を指す。
 */
class MarkdownFileContentSpec : FreeSpec({
    fun run(markdown: String, declare: context(FileConstraintScope) () -> Unit): List<String> =
        fixtureProject("docs/page.md" to markdown) { root ->
            val definition = architecture {
                files = wholeTree()
                "Page".role {
                    layout {
                        // The fixture's own project root marker, which the whole tree walk sees.
                        "gradlew".file()
                        "docs" {
                            "page".markdownFile()
                            declare()
                        }
                    }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck())
                .filterIsInstance<UnsatisfiedFileConstraint>()
                .map { "${it.declaration} @${it.line} ${it.reasons.joinToString { reason -> reason.text }}" }
        }

    fun content(markdown: String, block: MarkdownFileContentScope.() -> Unit): List<String> = run(markdown) { markdownFileContent(block) }

    val page = """
        ---
        title: Hello
        ---
        # Hello

        ## Install

        ## Usage
    """.trimIndent()

    "許した front matter と見出しだけを持つ Markdown は違反にならない" {
        content(page) {
            frontMatter(required = true) { required("title") { string() } }
            requiredHeading(1, "Hello") {
                requiredHeading(2, "Install")
                allowHeading(2, "Usage")
            }
        }.shouldBeEmpty()
    }

    "どの行も許さない見出しは違反になり、Markdown の行がつく (deny by default)" {
        val violations = content(
            """
                # A

                ## B
            """.trimIndent(),
        ) { requiredHeading(1) { allowHeading(2, "X") } }
        violations shouldHaveSize 1
        violations.single() shouldContain "B"
        violations.single() shouldContain "@3"
    }

    "足りない必須の見出しは違反になる" {
        content("# A\n") { requiredHeading(1) { requiredHeading(2, "Install") } } shouldHaveSize 1
    }

    "front matter は frontMatter { } を書かないと違反になる" {
        content(
            """
                ---
                title: x
                ---
            """.trimIndent(),
        ) { anythingInside() } shouldHaveSize 1
    }

    "front matter の中身は YAML の語彙で検査され、行はファイルの行になる" {
        val violations = content(
            """
                ---
                title: x
                secret: y
                ---
            """.trimIndent(),
        ) { frontMatter { allow("title") } }
        violations shouldHaveSize 1
        violations.single() shouldContain "@3"
    }

    "必須の front matter が無いと違反になる" {
        content("# A\n") { frontMatter(required = true) { allow("title") }; allowHeading(1) } shouldHaveSize 1
    }

    "allowLink を書くと、行き先を検査する" {
        content("[a](https://a.example) [b](./b.md)\n") { allowLink("https:*") } shouldHaveSize 1
        content("[a](https://a.example)\n") { allowLink("https:*") }.shouldBeEmpty()
    }

    "allowLink を書かなければリンクは検査しない" {
        content("[a](./b.md)\n") { anythingInside() }.shouldBeEmpty()
    }

    "mdFileContent { } は markdownFileContent { } の別名で、同じ検査をして同じ名前で報告する" {
        fun names(markdown: String, declare: context(FileConstraintScope) () -> Unit): List<String?> =
            fixtureProject("docs/page.md" to markdown) { root ->
                val definition = architecture {
                    files = wholeTree()
                    "Page".role {
                        layout {
                            "gradlew".file()
                            "docs" {
                                "page".markdownFile()
                                declare()
                            }
                        }
                    }
                }
                definition.validate(RealFileSystem(root), FileConstraintCheck())
                    .filterIsInstance<UnsatisfiedFileConstraint>()
                    .map { it.constraintName }
                    .distinct()
            }

        run(page) { mdFileContent { requiredHeading(1, "Hello") { requiredHeading(2, "Install") } } } shouldBe
            run(page) { markdownFileContent { requiredHeading(1, "Hello") { requiredHeading(2, "Install") } } }
        run(page) { mdFileContent { frontMatter { allow("title") }; requiredHeading(1) { allowHeading(2, "*") } } }.shouldBeEmpty()
        names("# A\n") { mdFileContent { requiredHeading(1, "Title") } } shouldBe listOf("markdownFileContent")
        names("# A\n") { "the shape of a page".mdFileContent { requiredHeading(1, "Title") } } shouldBe
            listOf("the shape of a page (markdownFileContent)")
    }

    "名前の無い mdFileContent { } と markdownFileContent { } を 1 つの Role に並べると、同じ制約が 2 つとして断る" {
        shouldThrow<KatachiDuplicateFileConstraintNameException> {
            architecture {
                "Page".role {
                    mdFileContent { requiredHeading(1) }
                    markdownFileContent { requiredHeading(1) }
                    layout { "page".markdownFile() }
                }
            }
        }.name shouldBe "markdownFileContent"
    }
})

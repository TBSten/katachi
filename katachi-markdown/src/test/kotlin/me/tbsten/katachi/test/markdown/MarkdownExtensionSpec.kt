@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.markdown

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.markdown.markdownFile
import me.tbsten.katachi.dsl.markdown.mdFile
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException
import me.tbsten.katachi.markdown.markdownFileContent
import me.tbsten.katachi.markdown.mdFileContent
import me.tbsten.katachi.test.fixture.fixtureProject

/**
 * Which files `markdownFileContent { }` and `mdFileContent { }` read: `.md` and `.markdown`, and nothing else.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.markdown.test` にしてはいけない。
 * captureDeclarationSite() が自分のフレームを読み飛ばし、宣言位置が kotest 内部を指す。
 */
class MarkdownExtensionSpec : FreeSpec({
    "Role の .md・.markdown 以外のファイルは読まない" {
        fixtureProject("docs/a.md" to "## A", "docs/b.markdown" to "## B", "docs/c.txt" to "## C") { root ->
            val definition = architecture {
                files = wholeTree()
                "Root".role { layout { "gradlew".file() } }
                "Page".role {
                    layout { "docs" / "*".file() }
                    // Every file breaks it (no level 1 heading), so a file is in the result exactly when it was read.
                    markdownFileContent { requiredHeading(1); allowHeading(2) }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck())
                .filterIsInstance<UnsatisfiedFileConstraint>()
                .map { it.path } shouldBe listOf("docs/a.md", "docs/b.markdown")
        }
    }

    "ファイルがあるのに .md も .markdown も無いと、検査できなかったと報告する" {
        fixtureProject("docs/page.mdx" to "# A") { root ->
            val definition = architecture {
                files = wholeTree()
                "Root".role { layout { "gradlew".file() } }
                "Page".role {
                    layout { "docs" / "*.mdx".file() }
                    mdFileContent { requiredHeading(1) }
                }
            }
            val cause = definition.validate(RealFileSystem(root), FileConstraintCheck())
                .single().shouldBeInstanceOf<UncheckedFileConstraint>().cause
                .shouldBeInstanceOf<KatachiContentNoMatchingFilesException>()
            cause.role shouldBe "Page"
            cause.constraintName shouldBe "markdownFileContent"
            cause.extensions shouldBe listOf(".md", ".markdown")
            cause.given shouldBe 1
            cause.message shouldContain "none of them a .md or .markdown file"
        }
    }

    "まだファイルが無い場所の block は何も報告しない" {
        fixtureProject { root ->
            val definition = architecture {
                files = wholeTree()
                "Root".role { layout { "gradlew".file() } }
                "Page".role {
                    layout { "docs" / "*".markdownFile() }
                    markdownFileContent { requiredHeading(1) }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck()).shouldBeEmpty()
        }
    }

    "mdFile() は markdownFile() の別名で、同じ .md のファイルを宣言する" {
        fixtureProject("README.md" to "## no title") { root ->
            val definition = architecture {
                files = wholeTree()
                "Readme".role {
                    layout { "gradlew".file(); "README".mdFile() }
                    mdFileContent { requiredHeading(1); allowHeading(2) }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck())
                .filterIsInstance<UnsatisfiedFileConstraint>()
                .map { it.path } shouldBe listOf("README.md")
        }
    }
})

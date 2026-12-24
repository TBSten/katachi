@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.markdown

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.markdown.markdownFile
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.filecontent.KatachiContentLineException
import me.tbsten.katachi.filecontent.KatachiContentPatternException
import me.tbsten.katachi.markdown.MarkdownFileContentScope
import me.tbsten.katachi.markdown.markdownFileContent
import me.tbsten.katachi.test.fixture.fixtureProject

/** What `markdownFileContent { }` refuses where it is declared, and which line of it each violation names. */
class MarkdownDeclarationSpec : FreeSpec({
    fun declare(block: MarkdownFileContentScope.() -> Unit) =
        architecture { "Readme".role { layout { "README".markdownFile() }; markdownFileContent(block) } }

    fun violations(markdown: String, block: MarkdownFileContentScope.() -> Unit): List<UnsatisfiedFileConstraint> =
        fixtureProject("README.md" to markdown) { root ->
            val definition = architecture {
                files = wholeTree()
                "Readme".role { layout { "gradlew".file(); "README".markdownFile() }; markdownFileContent(block) }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck()).filterIsInstance<UnsatisfiedFileConstraint>()
        }

    "1 から 6 でない見出しの level は、宣言の時点で katachi の例外で断る" {
        val failure = shouldThrow<KatachiContentLineException> { declare { allowHeading(7, "Deep") } }
        failure.line shouldBe "allowHeading(7, \"Deep\")"
        failure.message shouldContain "a level from 1 (#) to 6 (######)"
        shouldThrow<KatachiContentLineException> { declare { requiredHeading(0) } }.line shouldBe "requiredHeading(0, \"*\")"
    }

    "frontMatter を 2 回書くと宣言の時点で断る" {
        shouldThrow<KatachiContentLineException> {
            declare { frontMatter { allow("title") }; frontMatter(required = true) { allow("tags") } }
        }.line shouldBe "frontMatter { }"
    }

    "見出しのパターンは layout の key と同じ glob を読み、壊れていれば宣言の時点で断る" {
        violations("# v1\n\n# v2\n") { allowHeading(1, "v[12]") } shouldBe emptyList()
        violations("# [beta] API\n") { allowHeading(1, "\\[beta\\] API") } shouldBe emptyList()
        shouldThrow<KatachiContentPatternException> { declare { allowHeading(1, "a{b") } }.pattern shouldBe "a{b"
    }

    "違反の Declared at は、その違反を決めた行になる" {
        lateinit var title: DeclarationSite
        lateinit var install: DeclarationSite
        val markdown = """
            # katachi

            ## Other

            See [the site](https://example.com).
        """.trimIndent()
        val found = violations(markdown) {
            requiredHeading(1) { requiredHeading(2, "Install").also { install = DeclarationSite.capture() } }.also { title = DeclarationSite.capture() }
            allowLink("./*")
        }.associate { it.declaration to it.ruleDeclaredAt }
        // A heading nobody allowed: the line whose { } lists the headings of that section.
        found["/# katachi/## Other"] shouldBe title
        // A missing heading: the line that asked for it. A link nobody allowed: the block, which the helper above declares.
        found["/# katachi"] shouldBe install
        found["link https://example.com"]?.fileName shouldBe "MarkdownDeclarationSpec.kt"
    }

    "許されていない見出しの直し方は、足す行をそのまま出す" {
        val fix = violations("# katachi\n\n## Other\n") { requiredHeading(1) { } }.single().howToFix.last()
        fix.text shouldContain "Or allow it in the { } of the line at MarkdownDeclarationSpec.kt:"
        fix.code shouldBe listOf("allowHeading(2, \"Other\")")
    }
})

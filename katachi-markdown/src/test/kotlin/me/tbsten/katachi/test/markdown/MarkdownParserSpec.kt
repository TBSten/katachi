@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.markdown

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentLocation
import me.tbsten.katachi.markdown.internal.parseMarkdown

class MarkdownParserSpec : FreeSpec({
    "見出しをレベルで入れ子にして、行・桁を覚える" {
        val document = parseMarkdown(
            """
                # A

                ## B

                text

                ## C

                # D
            """.trimIndent(),
        )
        document.headings.map { it.text } shouldBe listOf("A", "D")
        val a = document.headings.first()
        a.children.map { it.text to it.location } shouldBe listOf("B" to ContentLocation(3, 1), "C" to ContentLocation(7, 1))
    }

    "Setext の見出しも読み、コードブロックの中の # は見出しにしない" {
        val document = parseMarkdown(
            """
                Title
                =====

                ```
                # not a heading
                ```

                Sub
                ---
            """.trimIndent(),
        )
        document.headings.single().children.map { it.text } shouldBe listOf("Sub")
        document.headings.single().text shouldBe "Title"
    }

    "front matter を切り出し、本文の行番号は元のままにする" {
        val document = parseMarkdown(
            """
                ---
                title: x
                ---
                # A
            """.trimIndent(),
        )
        document.frontMatter shouldBe "title: x"
        document.headings.single().location shouldBe ContentLocation(4, 1)
    }

    "閉じていない --- は front matter ではない" {
        parseMarkdown(
            """
                ---
                # A
            """.trimIndent(),
        ).frontMatter shouldBe null
    }

    "リンクの行き先を、inline・定義・autolink から集める" {
        val document = parseMarkdown(
            """
                [a](https://a.example) <https://b.example>

                [ref]: ./c.md
            """.trimIndent(),
        )
        document.links.map { it.destination } shouldBe listOf("https://a.example", "https://b.example", "./c.md")
    }
})

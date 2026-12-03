package me.tbsten.katachi.test.docs

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.docs.internal.htmlDocuments

/**
 * The Markdown the pages are written in, as HTML: the blocks and inline marks the pages use, and
 * that nothing the definition's words say becomes markup.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class DocumentationHtmlSpec : FreeSpec({
    "ページ" - {
        "拡張子だけ .html に変わり、置き場は同じ" {
            val pages = htmlDocuments(mapOf("README.md" to "# A", "domain/UseCase.md" to "# B"))

            pages.keys.toList() shouldContainExactly listOf("README.html", "domain/UseCase.html")
        }

        "最初の見出しが title になり、タグは含まれない" {
            html("# `UseCase` の *説明*") shouldContain "<title>UseCase の 説明</title>"
        }

        "script も外部ファイルも持たない" {
            val page = html("# A\n\ntext")

            page shouldNotContain "<script"
            page shouldNotContain "<link"
        }
    }

    "ブロック" - {
        "見出しは slug の id を持ち、同じ見出しには連番が付く" {
            val page = html("# A\n\n## Same\n\n## Same")

            page shouldContain "<h2 id=\"same\">Same</h2>"
            page shouldContain "<h2 id=\"same-1\">Same</h2>"
        }

        "段落は連なる行を 1 つにまとめる" {
            html("one\ntwo\n\nthree") shouldContain "<p>one\ntwo</p>\n<p>three</p>"
        }

        "コードブロックは言語を class にして、中身をエスケープする" {
            val page = html("```kt\nval a = <b>&\"x\"\n```")

            page shouldContain "<pre><code class=\"language-kt\">val a = &lt;b&gt;&amp;&quot;x&quot;</code></pre>"
        }

        "5 つのバッククオートの囲いの中の 3 つは閉じない" {
            val page = html("`````md\n```kt\nx\n```\n`````")

            page shouldContain "```kt\nx\n```</code></pre>"
        }

        "表は thead と tbody に分かれる" {
            val page = html("| A | B |\n| --- | --- |\n| 1 | `x` |")

            page shouldContain "<thead>\n<tr><th>A</th><th>B</th></tr>\n</thead>"
            page shouldContain "<tbody>\n<tr><td>1</td><td><code>x</code></td></tr>\n</tbody>"
        }

        "コードの中の \\| は 1 つのセルのまま" {
            html("| A |\n| --- |\n| `a\\|b` |") shouldContain "<td><code>a|b</code></td>"
        }

        "入れ子の箇条書きは li の中に ul が入る" {
            val page = html("- a\n  - b\n- c")

            page shouldContain "<ul>\n<li>a\n<ul>\n<li>b</li>\n</ul>\n</li>\n<li>c</li>\n</ul>"
        }

        "番号付きの箇条書きは開始番号を保つ" {
            html("3. a\n4. b") shouldContain "<ol start=\"3\">"
        }

        "引用と水平線" {
            val page = html("> quoted\n\n---")

            page shouldContain "<blockquote>\n<p>quoted</p>\n</blockquote>"
            page shouldContain "<hr>"
        }
    }

    "インライン" - {
        "強調・コード・リンク" {
            html("**a** *b* `c` [d](e.md)") shouldContain
                "<p><strong>a</strong> <em>b</em> <code>c</code> <a href=\"e.html\">d</a></p>"
        }

        "リンク先の .md は .html になり、# 以降は残る" {
            html("[a](../x/Y.md#section)") shouldContain "<a href=\"../x/Y.html#section\">"
        }

        "外部リンクと # だけのリンクはそのまま" {
            val page = html("[a](https://example.com/x.md) [b](#top)")

            page shouldContain "<a href=\"https://example.com/x.md\">"
            page shouldContain "<a href=\"#top\">"
        }

        "javascript: のリンクは文字だけが残る" {
            val page = html("[click](javascript:alert(1))")

            page shouldNotContain "<a "
            page shouldContain "click"
        }

        "生の HTML はエスケープされて文字になる" {
            val page = html("<script>alert(1)</script> <img src=x onerror=y>")

            page shouldNotContain "<script>alert"
            page shouldNotContain "<img"
            page shouldContain "&lt;script&gt;alert(1)&lt;/script&gt;"
        }

        "バックスラッシュで記号を文字として書ける" {
            html("\\*a\\* \\`b\\`") shouldContain "<p>*a* `b`</p>"
        }

        "単語の途中の _ は強調にならない" {
            html("snake_case_name") shouldContain "<p>snake_case_name</p>"
        }

        "閉じない ** は文字のまま" {
            html("a ** b") shouldContain "<p>a ** b</p>"
        }
    }

    "同じ入力は同じ出力" {
        val markdown = "# A\n\n- x\n\n| a |\n| - |\n| b |"

        html(markdown) shouldBe html(markdown)
    }
})

private fun html(markdown: String): String = htmlDocuments(mapOf("page.md" to markdown)).getValue("page.html")

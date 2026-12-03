package me.tbsten.katachi.intellij.uitest.pbt.placement

import io.kotest.property.Arb
import io.kotest.property.PropTest
import io.kotest.property.toPropTestConfig
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import me.tbsten.katachi.intellij.data.placement.generateCommandOf

abstract class ProvisionalContentPropertyTestBase {
    internal val seed = System.getProperty("katachi.pbt.seed")?.toLong() ?: 20260929L

    internal val scale = System.getProperty("katachi.pbt.scale")?.toDouble() ?: 1.0

    internal fun config() = PropTest(seed = seed, iterations = (300 * scale).toInt().coerceAtLeast(1)).toPropTestConfig()

    internal val tokens = listOf(
        "*/", "/*", "//", "-->", "--", "<!--", "--!>", "#", "'", "\"", "$", "`", " ", "\t", "\n", "\r\n", "\r", "\u2028",
        "日本語", "\\", "\\u000a", "package a", "import x", "a", "Z", "0", "-", "<", ">", "!", ";", "{", "}",
    )

    internal val valueArb: Arb<String> = Arb.list(Arb.element(tokens), 0..12).map { it.joinToString("") }

    internal val extensions = listOf("kt", "kts", "java", "gradle", "properties", "yaml", "yml", "toml", "sh", "xml", "md", "html", "KT", "Md")

    internal val silentNames = listOf("a.json", "a.JSON", "a.abc", "Makefile", "a.")

    internal val fileNameArb: Arb<String> = Arb.element(extensions.map { "File.$it" } + silentNames)

    internal val packageArb: Arb<String?> = Arb.element(
        listOf(null, "a", "a.b.c", "app_1.feature", "a..b", "a b", "1a", "a;", "", "a\nimport x", "日本語.x"),
    )

    /** The oracle's own table, apart from CommentSyntax: which marker a file name's comments use. */
    internal fun markerOf(fileName: String): String? = when (fileName.substringAfterLast('.', "").lowercase()) {
        "kt", "kts", "java", "gradle" -> "//"
        "properties", "yaml", "yml", "toml", "sh" -> "#"
        "xml", "md", "html" -> "<!--"
        else -> null
    }

    internal sealed interface Piece {
        val text: String
        data class Empty(override val text: String) : Piece
        data class Content(override val text: String) : Piece
    }

    /** Whole-line pieces that are empty (or content) for [marker]'s syntax, joined by line breaks. */
    internal fun piecesArb(marker: String): Arb<List<Piece>> {
        val empties = when (marker) {
            "//" -> listOf("", "   ", "package a.b", "package a.b;", "  package `x`", "// note", "//", "/* one */", "/* a\n b\n */ /* c */", "\t// t")
            "#" -> listOf("", "  ", "# note", "#", "   # deep", "#!/bin/sh")
            else -> listOf("", "  ", "<!-- note -->", "<!-- a\n b -->", "<!----> <!-- x -->")
        }
        val contents = when (marker) {
            "//" -> listOf("import a.b.C", "class A", "val x = 1", "x", "package a.b; import c", "/* a */ fun f() {}", "@Anno", "; ")
            "#" -> listOf("key=value", "a: b", "x", "package a", "// c")
            else -> listOf("<html>", "text", "# title", "<?xml version=\"1.0\"?>", "<a/> <!-- c -->")
        }
        return arbitrary {
            val n = Arb.int(0..8).bind()
            List(n) { if (Arb.int(0..3).bind() == 0) Piece.Content(Arb.element(contents).bind()) else Piece.Empty(Arb.element(empties).bind()) }
        }
    }

    /** A CharSequence over [inner] that remembers the highest index it was asked for. */
    internal class CountingChars(private val inner: String) : CharSequence {
        var maxIndex = -1
            private set
        override val length: Int get() = inner.length
        override fun get(index: Int): Char {
            if (index > maxIndex) maxIndex = index
            return inner[index]
        }
        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = throw AssertionError("the rule reads by index only")
        override fun toString(): String = throw AssertionError("the rule must not copy the text")
    }

    /** POSIX shell word splitting for the words [generateCommandOf] quotes; an unquoted char the shell would expand is rejected. */
    internal fun posixSplit(command: String): List<String> {
        val words = mutableListOf<String>()
        val word = StringBuilder()
        var inWord = false
        var i = 0
        while (i < command.length) {
            val c = command[i]
            when {
                c == '\'' -> {
                    val end = command.indexOf('\'', i + 1)
                    require(end >= 0) { "unterminated quote in $command" }
                    word.append(command, i + 1, end)
                    inWord = true
                    i = end + 1
                }
                c == ' ' -> {
                    if (inWord) words += word.toString()
                    word.clear()
                    inWord = false
                    i++
                }
                c == '\\' -> {
                    require(i + 1 < command.length) { "dangling backslash in $command" }
                    word.append(command[i + 1])
                    inWord = true
                    i += 2
                }
                c.isLetterOrDigit() && c.code < 128 || c in "_./:=@%+,-" -> {
                    word.append(c)
                    inWord = true
                    i++
                }
                else -> throw AssertionError("unquoted '$c' would be interpreted by the shell in $command")
            }
        }
        if (inWord) words += word.toString()
        return words
    }
}

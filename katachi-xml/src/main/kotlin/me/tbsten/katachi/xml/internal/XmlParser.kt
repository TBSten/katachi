@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.xml.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentLocation

/**
 * Reads [text] as one XML document into the tree the check looks at.
 *
 * Names are kept as written (`android:name`). The five predefined entities and character
 * references are decoded; a `DOCTYPE` is refused, so nothing outside the file is read.
 */
internal fun parseXml(text: String): XmlParseResult = try {
    XmlReader(text).readDocument()
} catch (e: XmlSyntaxError) {
    XmlParseResult.Invalid(e.message.orEmpty(), e.location)
}

private class XmlSyntaxError(message: String, val location: ContentLocation) : RuntimeException(message)

private const val MAX_DEPTH = 512

private class XmlReader(private val text: String) {
    private var pos = 0
    private var line = 1
    private var column = 1

    fun readDocument(): XmlParseResult {
        if (text.startsWith("\uFEFF")) advance(1)
        skipMisc()
        if (!startsWith("<") || startsWith("<!") || startsWith("<?")) fail("The root element was expected")
        val root = readElement(0)
        skipMisc()
        if (pos < text.length) fail("Unexpected content after the root element")
        return XmlParseResult.Parsed(root)
    }

    private fun readElement(depth: Int): XmlElement {
        if (depth > MAX_DEPTH) fail("Nesting deeper than $MAX_DEPTH levels")
        val at = here()
        advance(1)
        val name = readName("an element name")
        val attributes = readAttributes()
        if (startsWith("/>")) {
            advance(2)
            return XmlElement(name, at, attributes, emptyList(), "", at)
        }
        if (!startsWith(">")) fail("'>' or '/>' was expected after the attributes of <$name>")
        advance(1)
        val children = mutableListOf<XmlElement>()
        val body = StringBuilder()
        var textAt: ContentLocation? = null
        while (true) {
            if (pos >= text.length) fail("<$name> is not closed")
            when {
                startsWith("</") -> {
                    advance(2)
                    val closing = readName("the name of the closing tag")
                    if (closing != name) fail("</$closing> closes <$name>")
                    skipSpaces()
                    if (!startsWith(">")) fail("'>' was expected in </$name>")
                    advance(1)
                    return XmlElement(name, at, attributes, children, body.toString().trim(), textAt ?: at)
                }
                startsWith("<!--") -> skipComment()
                startsWith("<![CDATA[") -> {
                    val start = here()
                    advance(9)
                    val end = text.indexOf("]]>", pos)
                    if (end < 0) fail("A CDATA section is not closed")
                    val cdata = text.substring(pos, end)
                    if (cdata.isNotBlank() && textAt == null) textAt = start
                    body.append(cdata)
                    advance(end + 3 - pos)
                }
                startsWith("<?") -> skipProcessingInstruction()
                startsWith("<!") -> fail("A declaration such as <!DOCTYPE> is not supported")
                startsWith("<") -> children += readElement(depth + 1)
                else -> {
                    val start = here()
                    val chunk = readText()
                    if (chunk.isNotBlank() && textAt == null) textAt = start
                    body.append(chunk)
                }
            }
        }
    }

    private fun readAttributes(): List<XmlAttribute> {
        val attributes = mutableListOf<XmlAttribute>()
        while (true) {
            skipSpaces()
            if (startsWith(">") || startsWith("/>") || pos >= text.length) return attributes
            val at = here()
            val name = readName("an attribute name")
            skipSpaces()
            if (!startsWith("=")) fail("'=' was expected after the attribute name $name")
            advance(1)
            skipSpaces()
            val quote = text.getOrNull(pos)
            if (quote != '"' && quote != '\'') fail("A quoted value was expected for the attribute $name")
            advance(1)
            val value = StringBuilder()
            while (true) {
                if (pos >= text.length) fail("The value of the attribute $name is not closed")
                val c = text[pos]
                if (c == quote) break
                if (c == '<') fail("'<' must be written as &lt; in an attribute value")
                if (c == '&') value.append(readReference()) else {
                    value.append(c)
                    advance(1)
                }
            }
            advance(1)
            if (attributes.any { it.name == name }) throw XmlSyntaxError("The attribute $name is written twice", at)
            attributes += XmlAttribute(name, value.toString(), at)
        }
    }

    private fun readText(): String {
        val out = StringBuilder()
        while (pos < text.length && text[pos] != '<') {
            if (text[pos] == '&') out.append(readReference()) else {
                out.append(text[pos])
                advance(1)
            }
        }
        return out.toString()
    }

    private fun readReference(): String {
        val end = text.indexOf(';', pos)
        if (end < 0) fail("A '&' starts a reference that never ends with ';'")
        val body = text.substring(pos + 1, end)
        val decoded = when {
            body == "lt" -> "<"
            body == "gt" -> ">"
            body == "amp" -> "&"
            body == "quot" -> "\""
            body == "apos" -> "'"
            body.startsWith("#x") -> body.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
            body.startsWith("#") -> body.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) }
            else -> null
        } ?: fail("&$body; is not a reference this check reads (only &lt; &gt; &amp; &quot; &apos; and character references)")
        advance(end + 1 - pos)
        return decoded
    }

    private fun readName(what: String): String {
        val start = pos
        while (pos < text.length && (text[pos].isLetterOrDigit() || text[pos] in "_-.:")) advance(1)
        if (start == pos) fail("$what was expected")
        return text.substring(start, pos)
    }

    private fun skipMisc() {
        while (true) {
            skipSpaces()
            when {
                startsWith("<!--") -> skipComment()
                startsWith("<?") -> skipProcessingInstruction()
                startsWith("<!") -> fail("A declaration such as <!DOCTYPE> is not supported")
                else -> return
            }
        }
    }

    private fun skipComment() = skipPast("-->", "A comment is not closed")

    private fun skipProcessingInstruction() = skipPast("?>", "A processing instruction is not closed")

    private fun skipPast(end: String, problem: String) {
        val at = text.indexOf(end, pos)
        if (at < 0) fail(problem)
        advance(at + end.length - pos)
    }

    private fun skipSpaces() {
        while (pos < text.length && text[pos] in " \t\r\n") advance(1)
    }

    private fun startsWith(word: String) = text.startsWith(word, pos)

    private fun advance(count: Int) {
        repeat(count) {
            if (text[pos] == '\n') {
                line++
                column = 1
            } else {
                column++
            }
            pos++
        }
    }

    private fun here() = ContentLocation(line, column)

    private fun fail(message: String): Nothing = throw XmlSyntaxError(message, here())
}

@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.json.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentArray
import me.tbsten.katachi.filecontent.internal.ContentFormat
import me.tbsten.katachi.filecontent.internal.ContentMember
import me.tbsten.katachi.filecontent.internal.ContentNode
import me.tbsten.katachi.filecontent.internal.ContentObject
import me.tbsten.katachi.filecontent.internal.ContentParseResult
import me.tbsten.katachi.filecontent.internal.ContentScalar
import me.tbsten.katachi.filecontent.internal.ContentScalarKind

/**
 * The files `jsonFileContent { }` and `jsonFileSchema(...)` read: those named `*.json`.
 *
 * ## Example 1: the constraint of a JSON block
 * ```kt
 * val constraint = contentFileConstraint(JSON_FORMAT, buildContentShape(block), ::parseJson)
 * ```
 */
@InternalKatachiApi
public val JSON_FORMAT: ContentFormat = ContentFormat(name = "JSON", extensions = listOf(".json"))

/**
 * Reads [text] as strict JSON (RFC 8259) into a [ContentNode] tree that remembers where every
 * value and key started.
 *
 * Comments, trailing commas and single quotes are refused: a file the check reads is a file every
 * other tool reads the same way.
 *
 * ## Example 1: a parsed object
 * ```kt
 * val result = parseJson("""{ "name": "app" }""")
 * ```
 */
@InternalKatachiApi
public fun parseJson(text: String): ContentParseResult = try {
    ContentParseResult.Parsed(JsonReader(text).readDocument())
} catch (e: JsonSyntaxError) {
    ContentParseResult.Invalid(e.message.orEmpty(), e.location)
}

private class JsonReader(text: String) {
    private val cur = JsonCursor(text)

    fun readDocument(): ContentNode {
        if (cur.peek() == '\uFEFF') cur.advance()
        cur.skipWhitespace()
        val root = readValue(0)
        cur.skipWhitespace()
        if (!cur.atEnd) cur.fail("Unexpected '${cur.peek()}' after the end of the value")
        return root
    }

    private fun readValue(depth: Int): ContentNode {
        if (depth > MAX_DEPTH) cur.fail("Nesting deeper than $MAX_DEPTH levels")
        if (cur.atEnd) cur.fail("Unexpected end of the file, a value was expected")
        return when (val c = cur.peek()) {
            '{' -> readObject(depth)
            '[' -> readArray(depth)
            '"' -> {
                val at = cur.here()
                ContentScalar(at, ContentScalarKind.String, cur.readString())
            }
            't' -> cur.readLiteral("true", ContentScalarKind.Boolean)
            'f' -> cur.readLiteral("false", ContentScalarKind.Boolean)
            'n' -> cur.readLiteral("null", ContentScalarKind.Null)
            '-', in '0'..'9' -> cur.readNumber()
            else -> cur.fail(valueExpected(c))
        }
    }

    private fun readObject(depth: Int): ContentNode {
        val at = cur.here()
        cur.advance()
        val members = mutableListOf<ContentMember>()
        cur.skipWhitespace()
        if (cur.peek() == '}') {
            cur.advance()
            return ContentObject(at, members)
        }
        while (true) {
            cur.skipWhitespace()
            if (cur.peek() != '"') cur.fail(memberNameExpected())
            val keyAt = cur.here()
            val key = cur.readString()
            cur.skipWhitespace()
            if (cur.peek() != ':') cur.fail("':' was expected after the member name \"$key\"")
            cur.advance()
            cur.skipWhitespace()
            members += ContentMember(key, keyAt, readValue(depth + 1))
            cur.skipWhitespace()
            when (cur.peek()) {
                ',' -> cur.advance()
                '}' -> {
                    cur.advance()
                    return ContentObject(at, members)
                }
                else -> cur.fail("',' or '}' was expected")
            }
        }
    }

    private fun readArray(depth: Int): ContentNode {
        val at = cur.here()
        cur.advance()
        val items = mutableListOf<ContentNode>()
        cur.skipWhitespace()
        if (cur.peek() == ']') {
            cur.advance()
            return ContentArray(at, items)
        }
        while (true) {
            cur.skipWhitespace()
            items += readValue(depth + 1)
            cur.skipWhitespace()
            when (cur.peek()) {
                ',' -> cur.advance()
                ']' -> {
                    cur.advance()
                    return ContentArray(at, items)
                }
                else -> cur.fail("',' or ']' was expected")
            }
        }
    }

    // JSON that other tools take (tsconfig.json, .eslintrc.json) often has comments and trailing commas, and
    // this parser refuses both. Naming them says why a file that opens fine elsewhere is invalid here.
    private fun memberNameExpected(): String = when (cur.peek()) {
        '}' -> "A trailing comma is not allowed in strict JSON: a member name in double quotes was expected"
        '/' -> "Comments are not allowed in strict JSON: a member name in double quotes was expected"
        else -> "A member name in double quotes was expected"
    }

    private fun valueExpected(c: Char): String = when (c) {
        ']' -> "A trailing comma is not allowed in strict JSON: a value was expected"
        '/' -> "Comments are not allowed in strict JSON: a value was expected"
        else -> "Unexpected '$c', a value was expected"
    }

    private companion object {
        const val MAX_DEPTH = 512
    }
}

package me.tbsten.katachi.diff.internal

import java.math.BigDecimal

internal fun DiffData.Record.writeYamlMembers(out: StringBuilder, diffDataIndent: Int, firstInline: Boolean = false) {
    members.forEachIndexed { index, (name, node) ->
        // The first key of a record that is a list item sits on the item's "- " line.
        if (index > 0 || !firstInline) out.diffDataIndent(diffDataIndent)
        out.append(yamlKey(name)).append(':')
        node.writeYamlValue(out, diffDataIndent)
    }
}

internal fun DiffData.Items.writeYamlItems(out: StringBuilder, diffDataIndent: Int) {
    for (node in items) {
        out.diffDataIndent(diffDataIndent).append("- ")
        when {
            node is DiffData.Record && node.members.isNotEmpty() -> node.writeYamlMembers(out, diffDataIndent + 1, firstInline = true)
            // A list straight inside a list: flow style keeps it on the item's line.
            node is DiffData.Items && node.items.isNotEmpty() -> out.append(node.renderJsonInline()).append('\n')
            else -> out.append(node.yamlScalar()).append('\n')
        }
    }
}

internal fun DiffData.writeYamlValue(out: StringBuilder, diffDataIndent: Int) {
    when {
        this is DiffData.Record && members.isNotEmpty() -> {
            out.append('\n')
            writeYamlMembers(out, diffDataIndent + 1)
        }

        this is DiffData.Items && items.isNotEmpty() -> {
            out.append('\n')
            writeYamlItems(out, diffDataIndent + 1)
        }

        else -> out.append(' ').append(yamlScalar()).append('\n')
    }
}

internal fun DiffData.yamlScalar(): String = when (this) {
    // Always quoted, in JSON's own string form: a value then reads as text whatever it holds ("no", "1e3", a
    // commit SHA of digits alone), and the same key is written the same way from one report to the next.
    is DiffData.Text -> quoted(value)
    is DiffData.Integer -> value.toString()
    is DiffData.Decimal -> plainDecimal(value)
    is DiffData.Flag -> value.toString()
    DiffData.Null -> "null"
    is DiffData.Record -> "{}"
    is DiffData.Items -> "[]"
}

// JSON is a subset of YAML's flow style, so a nested list needs no second writer.
internal fun DiffData.renderJsonInline(): String = when (this) {
    is DiffData.Items -> items.joinToString(", ", "[", "]") { it.renderJsonInline() }
    is DiffData.Record -> members.joinToString(", ", "{", "}") { (name, node) -> quoted(name) + ": " + node.renderJsonInline() }
    else -> yamlScalar()
}

// Plain only when no YAML reader, of 1.1 or of 1.2, could take the key for anything but this text: a word
// of letters and digits that starts with a letter and is not one YAML reads as a boolean or a null.
internal fun yamlKey(name: String): String =
    if (YAML_PLAIN.matches(name) && name.lowercase() !in YAML_RESERVED) name else quoted(name)

internal val YAML_PLAIN: Regex = Regex("[A-Za-z][A-Za-z0-9_]*")

internal val YAML_RESERVED: Set<String> = setOf("true", "false", "yes", "no", "on", "off", "y", "n", "null")

// Without an exponent: YAML 1.1 reads "1.0E7" as text, since it wants a sign after the E.
internal fun plainDecimal(value: Double): String {
    val plain = BigDecimal.valueOf(value).toPlainString()
    return if ('.' in plain) plain else "$plain.0"
}

internal const val YAML_UNPRINTABLE: String = "\u2028\u2029\uFEFF\uFFFE\uFFFF"

internal fun quoted(value: String): String = StringBuilder().appendQuoted(value).toString()

internal fun StringBuilder.diffDataIndent(level: Int): StringBuilder {
    repeat(level) { append("  ") }
    return this
}

// Escapes past what JSON asks for: YAML's double quoted style takes NEL, LS and PS for line breaks and
// has no place for DEL, the C1 controls, the byte order mark or the two noncharacters, and each is still a
// valid JSON escape.
internal fun StringBuilder.appendQuoted(value: String): StringBuilder {
    append('"')
    for (char in value) {
        when (char) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            else ->
                if (char < ' ' || char in '\u007F'..'\u009F' || char in YAML_UNPRINTABLE) {
                    append("\\u").append(char.code.toString(16).padStart(4, '0'))
                } else {
                    append(char)
                }
        }
    }
    return append('"')
}

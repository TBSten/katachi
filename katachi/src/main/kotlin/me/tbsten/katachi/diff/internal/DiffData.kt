package me.tbsten.katachi.diff.internal

// Own tree, not JsonEncoder (later layer): the JSON and the YAML are written from the same values in the same order.
internal sealed interface DiffData {
    class Text(val value: String) : DiffData
    class Integer(val value: Int) : DiffData
    class Decimal(val value: Double) : DiffData
    class Flag(val value: Boolean) : DiffData
    data object Null : DiffData
    class Record(val members: List<Pair<String, DiffData>>) : DiffData
    class Items(val items: List<DiffData>) : DiffData
}

internal class DiffRecordBuilder {
    private val members = mutableListOf<Pair<String, DiffData>>()

    // Null is written rather than left out, so every record of a kind has the same keys.
    fun put(name: String, value: String?) {
        members += name to (value?.let(DiffData::Text) ?: DiffData.Null)
    }

    fun put(name: String, value: Int) {
        members += name to DiffData.Integer(value)
    }

    fun put(name: String, value: Double) {
        members += name to DiffData.Decimal(value)
    }

    fun put(name: String, value: Boolean) {
        members += name to DiffData.Flag(value)
    }

    fun put(name: String, value: DiffData?) {
        members += name to (value ?: DiffData.Null)
    }

    fun put(name: String, items: List<DiffData>) {
        members += name to DiffData.Items(items)
    }

    fun build(): DiffData.Record = DiffData.Record(members.toList())
}

internal inline fun diffRecord(block: DiffRecordBuilder.() -> Unit): DiffData.Record =
    DiffRecordBuilder().apply(block).build()

internal fun DiffData.renderJson(): String {
    val out = StringBuilder()
    writeJson(out, diffDataIndent = 0)
    return out.append('\n').toString()
}

private fun DiffData.writeJson(out: StringBuilder, diffDataIndent: Int) {
    when (this) {
        is DiffData.Text -> out.appendQuoted(value)
        is DiffData.Integer -> out.append(value)
        is DiffData.Decimal -> out.append(plainDecimal(value))
        is DiffData.Flag -> out.append(value)
        DiffData.Null -> out.append("null")
        is DiffData.Record -> {
            if (members.isEmpty()) {
                out.append("{}")
                return
            }
            out.append("{\n")
            members.forEachIndexed { index, (name, node) ->
                out.diffDataIndent(diffDataIndent + 1).appendQuoted(name).append(": ")
                node.writeJson(out, diffDataIndent + 1)
                if (index < members.lastIndex) out.append(',')
                out.append('\n')
            }
            out.diffDataIndent(diffDataIndent).append('}')
        }

        is DiffData.Items -> {
            if (items.isEmpty()) {
                out.append("[]")
                return
            }
            out.append("[\n")
            items.forEachIndexed { index, node ->
                out.diffDataIndent(diffDataIndent + 1)
                node.writeJson(out, diffDataIndent + 1)
                if (index < items.lastIndex) out.append(',')
                out.append('\n')
            }
            out.diffDataIndent(diffDataIndent).append(']')
        }
    }
}

internal fun DiffData.renderYaml(): String {
    val out = StringBuilder()
    when (this) {
        is DiffData.Record -> if (members.isEmpty()) out.append("{}\n") else writeYamlMembers(out, diffDataIndent = 0)
        is DiffData.Items -> if (items.isEmpty()) out.append("[]\n") else writeYamlItems(out, diffDataIndent = 0)
        else -> out.append(yamlScalar()).append('\n')
    }
    return out.toString()
}

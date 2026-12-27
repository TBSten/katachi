package me.tbsten.katachi.docs.internal

import me.tbsten.katachi.dsl.Description
import me.tbsten.katachi.dsl.Examples
import me.tbsten.katachi.dsl.Group
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.dsl.Summary
import me.tbsten.katachi.dsl.internal.MetadataValues

// The one file a `format = Json` run writes, next to nothing else: the whole reference is in it.
internal const val JSON_PATH: String = "architecture.json"

// Bumped when a key is renamed, removed or changes its meaning. Adding a key does not bump it.
internal const val JSON_SCHEMA_VERSION: Int = 1

internal fun roleReferenceJson(
    reference: Reference,
    selection: DocumentSelection = DocumentSelection.Everything,
): String {
    val architecture = reference.architecture
    val groups = mutableListOf<JsonValue>()
    val roles = mutableListOf<JsonValue>()
    for (role in architecture.roles.filter { it.isDocumented && selection.includes(it.qualifiedName) }) {
        roles += roleJson(role, group = null, reference)
    }
    for (group in architecture.groups) collect(group, parent = null, reference, selection, groups, roles)
    return jsonObject {
        put("schemaVersion", JSON_SCHEMA_VERSION)
        put("title", reference.rootName)
        put("summary", architecture.metadata[Summary].orBlank())
        put("description", architecture.metadata[Description].orBlank()?.trim())
        put("groups", groups)
        put("roles", roles)
    }.render()
}

// A group that opted out takes its subtree with it, as it does for the pages.
private fun collect(
    group: Group,
    parent: Group?,
    reference: Reference,
    selection: DocumentSelection,
    groups: MutableList<JsonValue>,
    roles: MutableList<JsonValue>,
) {
    if (!group.isDocumented) return
    if (selection.includes(group.qualifiedName)) {
        groups += jsonObject {
            put("name", group.name)
            put("qualifiedName", group.qualifiedName)
            put("title", group.displayName)
            put("summary", group[Summary].orBlank())
            put("description", group.metadata.descriptionText())
            put("parent", parent?.qualifiedName)
        }
    }
    for (role in group.roles.filter { it.isDocumented && selection.includes(it.qualifiedName) }) {
        roles += roleJson(role, group, reference)
    }
    for (child in group.groups) collect(child, group, reference, selection, groups, roles)
}

private fun roleJson(role: Role, group: Group?, reference: Reference): JsonValue = jsonObject {
    put("name", role.name)
    put("qualifiedName", role.qualifiedName)
    put("title", role.displayName)
    put("summary", role[Summary].orBlank())
    put("description", role.metadata.descriptionText())
    put("group", group?.qualifiedName)
    put(
        "placements",
        reference.placements[role].orEmpty().map { placement ->
            jsonObject {
                put("module", placement.module)
                put("path", placement.path)
                put("description", placement.description)
                put("isDirectory", placement.isDirectory)
            }
        },
    )
    put("constraints", reference.constraintSections(role).items.map { JsonValue.Str(it.name) })
    put(
        "examples",
        role[Examples].orEmpty().map { example ->
            jsonObject {
                put("name", example.name)
                put("description", example.description)
            }
        },
    )
}

private fun MetadataValues.descriptionText(): String? = this[Description].orBlank()?.trim()

internal sealed interface JsonValue {
    class Str(val value: String) : JsonValue
    class Num(val value: Int) : JsonValue
    class Bool(val value: Boolean) : JsonValue
    object Null : JsonValue
    class Obj(val members: List<Pair<String, JsonValue>>) : JsonValue
    class Arr(val items: List<JsonValue>) : JsonValue
}

// Every key is written, `null` when there is no value: a reader never has to tell a missing key
// from an empty one, and the keys keep a fixed order so two runs write the same bytes.
internal class JsonObjectBuilder {
    private val members = mutableListOf<Pair<String, JsonValue>>()

    fun put(name: String, value: String?) {
        members += name to if (value == null) JsonValue.Null else JsonValue.Str(value)
    }

    fun put(name: String, value: Int) {
        members += name to JsonValue.Num(value)
    }

    fun put(name: String, value: Boolean) {
        members += name to JsonValue.Bool(value)
    }

    fun put(name: String, items: List<JsonValue>) {
        members += name to JsonValue.Arr(items)
    }

    fun build(): JsonValue.Obj = JsonValue.Obj(members.toList())
}

internal inline fun jsonObject(block: JsonObjectBuilder.() -> Unit): JsonValue.Obj =
    JsonObjectBuilder().apply(block).build()

internal fun JsonValue.render(): String {
    val out = StringBuilder()
    writeTo(out, indent = 0)
    return out.append('\n').toString()
}

private fun JsonValue.writeTo(out: StringBuilder, indent: Int) {
    when (this) {
        is JsonValue.Str -> out.appendJsonString(value)
        is JsonValue.Num -> out.append(value)
        is JsonValue.Bool -> out.append(value)
        JsonValue.Null -> out.append("null")
        is JsonValue.Obj -> out.writeContainer('{', '}', members, indent) { (name, node) ->
            appendJsonString(name).append(": ")
            node.writeTo(this, indent + 1)
        }

        is JsonValue.Arr -> out.writeContainer('[', ']', items, indent) { node ->
            node.writeTo(this, indent + 1)
        }
    }
}

private fun <T> StringBuilder.writeContainer(
    open: Char,
    close: Char,
    items: List<T>,
    indent: Int,
    writeItem: StringBuilder.(T) -> Unit,
) {
    if (items.isEmpty()) {
        append(open).append(close)
        return
    }
    append(open).append('\n')
    items.forEachIndexed { index, item ->
        append(INDENT.repeat(indent + 1))
        writeItem(item)
        if (index < items.lastIndex) append(',')
        append('\n')
    }
    append(INDENT.repeat(indent)).append(close)
}

private const val INDENT: String = "  "

private fun StringBuilder.appendJsonString(value: String): StringBuilder {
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
                if (char < ' ') {
                    append("\\u").append(char.code.toString(16).padStart(4, '0'))
                } else {
                    append(char)
                }
        }
    }
    return append('"')
}

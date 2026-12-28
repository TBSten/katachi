@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.json.internal

import io.github.optimumcode.json.schema.ErrorCollector
import io.github.optimumcode.json.schema.JsonSchema
import io.github.optimumcode.json.schema.ValidationError
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import me.tbsten.katachi.dsl.FileConstraintFix
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentArray
import me.tbsten.katachi.filecontent.internal.ContentLocation
import me.tbsten.katachi.filecontent.internal.ContentNode
import me.tbsten.katachi.filecontent.internal.ContentObject
import me.tbsten.katachi.filecontent.internal.ContentScalar
import me.tbsten.katachi.filecontent.internal.ContentScalarKind
import me.tbsten.katachi.filecontent.internal.ContentViolation

/**
 * The check of one parsed file against [schema], as the function a `contentFileConstraint` takes.
 *
 * ## Example 1: the checker of a schema read once for the run
 * ```kt
 * val constraint = contentFileConstraint(JSON_FORMAT, ::parseJson) { subject -> schemaChecker(source.load(subject)) }
 * ```
 */
@InternalKatachiApi
public fun schemaChecker(schema: JsonSchema): (ContentNode) -> List<ContentViolation> = { root -> checkAgainstSchema(root, schema) }

/**
 * Checks [root] against [schema] and answers one violation per error the validator reports, each
 * placed at the line of the value (or key) it is about.
 *
 * ## Example 1: a schema that wants an object
 * ```kt
 * val violations = checkAgainstSchema(root, JsonSchema.fromDefinition("""{"type":"object"}"""))
 * ```
 */
@InternalKatachiApi
public fun checkAgainstSchema(root: ContentNode, schema: JsonSchema): List<ContentViolation> {
    val errors = mutableListOf<ValidationError>()
    schema.validate(root.toJsonElement(), ErrorCollector { errors += it })
    return closestBranches(errors).map { error ->
        val pointer = error.objectPath.toString()
        ContentViolation(
            path = pointer.asDisplayPath(),
            location = root.locationOf(pointer.segments()),
            reasons = listOf("Schema" to readable(error.message)),
            howToFix = listOf(FileConstraintFix("Change the value to satisfy the schema, or change the schema")),
        )
    }
}

private fun ContentNode.toJsonElement(): JsonElement = when (this) {
    is ContentObject -> JsonObject(members.associate { it.key to it.value.toJsonElement() })
    is ContentArray -> JsonArray(items.map { it.toJsonElement() })
    is ContentScalar -> when (kind) {
        ContentScalarKind.String -> JsonPrimitive(text)
        ContentScalarKind.Number -> text.toBigDecimalOrNull()?.let(::JsonPrimitive) ?: JsonPrimitive(text)
        ContentScalarKind.Boolean -> JsonPrimitive(text == "true")
        ContentScalarKind.Null -> JsonNull
    }
}

/** `#/a/0/b` and `/a/0/b` are both the pointer to member `b` of the first item of `a`. */
private fun String.segments(): List<String> =
    removePrefix("#").split('/').drop(1).map { it.replace("%2F", "/").replace("~1", "/").replace("~0", "~") }

private fun String.asDisplayPath(): String {
    val parts = segments()
    return if (parts.isEmpty()) "$" else parts.joinToString(separator = "") { if (it.all(Char::isDigit)) "[$it]" else ".$it" }.let { "$$it" }
}

/** The deepest value the [path] reaches; a path that leaves the file stops at the last value it found. */
private fun ContentNode.locationOf(path: List<String>): ContentLocation {
    var node: ContentNode = this
    var location = location
    for (segment in path) {
        node = when (val current = node) {
            is ContentObject -> {
                val member = current.members.lastOrNull { it.key == segment } ?: return location
                location = member.keyLocation
                member.value
            }
            is ContentArray -> {
                val item = segment.toIntOrNull()?.let { current.items.getOrNull(it) } ?: return location
                location = item.location
                item
            }
            is ContentScalar -> return location
        }
    }
    return location
}

// The validator reports what every branch of a `oneOf` / `anyOf` said about the value, so one mistake in a
// workflow or a tsconfig comes with a few errors of the branches it was never meant for, and one of them
// points at a line that is correct. Only the branch that came closest (the fewest errors) is kept.
private fun closestBranches(errors: List<ValidationError>): List<ValidationError> =
    reduceBranches(errors.map { it to it.schemaPath.toString().split('/') }, from = 0).map { it.first }

private val BRANCHING = setOf("oneOf", "anyOf")

private fun reduceBranches(errors: List<Pair<ValidationError, List<String>>>, from: Int): List<Pair<ValidationError, List<String>>> {
    fun branchAt(segments: List<String>): Int? =
        (from until segments.size - 1).firstOrNull { segments[it] in BRANCHING }
    val plain = errors.filter { branchAt(it.second) == null }
    val branching = errors.filter { branchAt(it.second) != null }
    val closest = branching
        .groupBy { (_, segments) -> segments.take(branchAt(segments)!! + 1) }
        .flatMap { (prefix, group) ->
            val branches = group.groupBy { (_, segments) -> segments[prefix.size] }
            val best = branches.entries.minWith(compareBy({ it.value.size }, { it.key.toIntOrNull() ?: Int.MAX_VALUE }))
            reduceBranches(best.value, from = prefix.size + 1)
        }
    val keep = (plain + closest).toSet()
    return errors.filter { it in keep }
}

// `false` as a schema (a key a branch forbids) is reported as "all values fail against the false schema", which
// reads as if the value were wrong rather than not allowed.
private fun readable(message: String): String =
    if (message == "all values fail against the false schema") "not allowed here (the schema forbids this key or value)" else message

package me.tbsten.katachi.filecontent.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintFix
import me.tbsten.katachi.filecontent.FileContentScope
import me.tbsten.katachi.filecontent.FileContentScopeImpl

/**
 * Builds the shape a `<format>FileContent { }` block writes.
 *
 * Runs the block once, so a line katachi cannot read is refused where the block is declared.
 *
 * ## Example 1: the shape of a block that allows one key
 * ```kt
 * val shape = buildContentShape { allow("name") { string() } }
 * ```
 */
@InternalKatachiApi
public fun buildContentShape(block: FileContentScope.() -> Unit): ContentShape {
    // The line of the format's own block: this function is called from there, and it is where a top-level key is added.
    val declaredAt = DeclarationSite.capture()
    return ContentShape(FileContentScopeImpl(declaredAt).apply(block).alternatives(), declaredAt)
}

/**
 * Holds a parsed file to a shape and answers with every way it differs.
 *
 * ## Example 1: the violations of a file with a key no line allows
 * ```kt
 * val violations = checkContent(root, buildContentShape { allow("name") })
 * ```
 */
@InternalKatachiApi
public fun checkContent(root: ContentNode, shape: ContentShape): List<ContentViolation> =
    buildList { checkValue(root, shape.alternatives, "$", shape.declaredAt, this) }

// site is the line that says what this value is: the key line, or the array line for an element.
private fun checkValue(node: ContentNode, shapes: List<ValueShape>, path: String, site: DeclarationSite, out: MutableList<ContentViolation>) {
    if (shapes.any { it == ValueShape.Anything }) return
    when (node) {
        is ContentScalar -> if (shapes.none { it.acceptsScalar(node) }) out += mismatch(node, shapes, path, site)
        is ContentObject -> {
            val objects = shapes.filterIsInstance<ValueShape.Obj>()
            if (objects.isEmpty()) out += mismatch(node, shapes, path, site) else out += closest(objects) { checkObject(node, this, path, it) }
        }
        is ContentArray -> {
            val arrays = shapes.filterIsInstance<ValueShape.Arr>()
            if (arrays.isEmpty()) out += mismatch(node, shapes, path, site) else out += closest(arrays) { checkArray(node, this, path, it) }
        }
    }
}

private fun <S> closest(candidates: List<S>, check: S.(MutableList<ContentViolation>) -> Unit): List<ContentViolation> =
    candidates.map { shape -> buildList { shape.check(this) } }.minBy { it.size }

private fun checkObject(node: ContentObject, shape: ValueShape.Obj, path: String, out: MutableList<ContentViolation>) {
    val firstOf = mutableMapOf<String, ContentMember>()
    for (member in node.members) {
        val childPath = path.child(member.key)
        val first = firstOf.getOrPut(member.key) { member }
        if (first !== member) {
            out += duplicateKey(member, first, childPath)
            continue
        }
        val matching = shape.lines.filter { it.pattern.matches(member.key) }
        when {
            matching.isNotEmpty() -> checkValue(member.value, matching.flatMap { it.value }, childPath, matching.first().declaredAt, out)
            shape.anythingElse != null -> checkValue(member.value, shape.anythingElse, childPath, shape.declaredAt, out)
            else -> out += keyNotAllowed(member, shape, childPath)
        }
    }
    for (line in shape.lines.filter { it.required }) {
        if (node.members.none { line.pattern.matches(it.key) }) out += missingKey(node, line, path)
    }
}

private fun checkArray(node: ContentArray, shape: ValueShape.Arr, path: String, out: MutableList<ContentViolation>) {
    shape.count?.let { count -> countViolation(node.items.size, count, "elements", "the array at $path", path, node.location)?.let { out += it } }
    node.items.forEachIndexed { index, item ->
        val itemPath = "$path[$index]"
        if (shape.items == null) {
            out += ContentViolation(
                path = itemPath,
                location = item.location,
                reasons = listOf(NOT_ALLOWED to "an element (${item.describe()})"),
                howToFix = listOf(
                    FileConstraintFix("Remove the element"),
                    FileConstraintFix("Or allow it in the { } of the array line at ${shape.declaredAt}:", code = listOf("items { anything() }")),
                ),
                declaredAt = shape.declaredAt,
            )
        } else {
            checkValue(item, shape.items, itemPath, shape.declaredAt, out)
        }
    }
}

private fun ValueShape.acceptsScalar(node: ContentScalar): Boolean = when (this) {
    is ValueShape.Text -> node.kind == ContentScalarKind.String && (pattern?.matches(node.text) ?: true)
    ValueShape.NumberValue -> node.kind == ContentScalarKind.Number
    ValueShape.BooleanValue -> node.kind == ContentScalarKind.Boolean
    ValueShape.NullValue -> node.kind == ContentScalarKind.Null
    is ValueShape.OneOf -> node.kind == ContentScalarKind.String && node.text in values
    ValueShape.Anything -> true
    is ValueShape.Obj, is ValueShape.Arr -> false
}

private fun mismatch(node: ContentNode, shapes: List<ValueShape>, path: String, site: DeclarationSite): ContentViolation = ContentViolation(
    path = path,
    location = node.location,
    reasons = listOf("Expected" to shapes.map { it.describe() }.distinct().joinToString(" or "), "Found" to node.describe()),
    howToFix = listOf(
        FileConstraintFix("Change the value at $path to the shape it is expected to have"),
        FileConstraintFix("Or change the line at $site if the value is right"),
    ),
    declaredAt = site,
)

private fun ValueShape.describe(): String = when (this) {
    is ValueShape.Text -> if (pattern == null) "a string" else "a string matching \"${pattern.source}\""
    ValueShape.NumberValue -> "a number"
    ValueShape.BooleanValue -> "a boolean"
    ValueShape.NullValue -> "null"
    is ValueShape.OneOf -> "one of " + values.joinToString(", ") { "\"$it\"" }
    ValueShape.Anything -> "anything"
    is ValueShape.Obj -> "an object"
    is ValueShape.Arr -> "an array"
}

internal fun ContentNode.describe(): String = when (this) {
    is ContentObject -> "an object"
    is ContentArray -> "an array"
    is ContentScalar -> when (kind) {
        ContentScalarKind.String -> "a string \"${text.take(40)}${if (text.length > 40) "..." else ""}\""
        ContentScalarKind.Number -> "a number $text"
        ContentScalarKind.Boolean -> "a boolean $text"
        ContentScalarKind.Null -> "null"
    }
}

private val IDENTIFIER = Regex("[A-Za-z_][A-Za-z0-9_]*")

private fun String.child(key: String): String =
    if (IDENTIFIER.matches(key)) "$this.$key" else "$this[\"${key.replace("\\", "\\\\").replace("\"", "\\\"")}\"]"

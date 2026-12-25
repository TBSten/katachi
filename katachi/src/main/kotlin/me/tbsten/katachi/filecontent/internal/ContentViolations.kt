package me.tbsten.katachi.filecontent.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.FileConstraintFix

internal const val NOT_ALLOWED: String = "Not allowed"
private const val MISSING: String = "Missing"
private const val TOO_MANY: String = "Too many"
private const val COUNT: String = "Count"

internal fun duplicateKey(member: ContentMember, first: ContentMember, path: String): ContentViolation = ContentViolation(
    path = path,
    location = member.keyLocation,
    reasons = listOf("Duplicate key" to "\"${member.key}\" (first written on line ${first.keyLocation.line})"),
    howToFix = listOf(FileConstraintFix("Remove one of the two; a reader that keeps the last one silently drops the other")),
)

internal fun keyNotAllowed(member: ContentMember, shape: ValueShape.Obj, path: String): ContentViolation = ContentViolation(
    path = path,
    location = member.keyLocation,
    reasons = listOf(NOT_ALLOWED to "key \"${member.key}\""),
    allowed = shape.lines.takeIf { it.isNotEmpty() }?.let { lines -> "Allowed here" to lines.map { it.pattern.source } },
    howToFix = listOf(
        FileConstraintFix("Remove the key from the file"),
        FileConstraintFix("Or allow it in the { } of the line at ${shape.declaredAt}:", code = listOf("allow(\"${member.key.escaped()}\")")),
    ),
    declaredAt = shape.declaredAt,
)

internal fun missingKey(node: ContentObject, line: KeyLine, path: String): ContentViolation {
    val literal = line.pattern.isLiteral
    return ContentViolation(
        path = path,
        location = node.location,
        reasons = listOf(MISSING to if (literal) "key \"${line.pattern.source}\"" else "a key matching \"${line.pattern.source}\""),
        howToFix = listOf(
            FileConstraintFix("Add ${if (literal) "the key" else "such a key"} to the object at $path"),
            FileConstraintFix("Or write allow in place of required on the line at ${line.declaredAt}, if a file may go without it"),
        ),
        declaredAt = line.declaredAt,
    )
}

/**
 * The violation of [found] things against [bounds], or `null` when the number is within them.
 *
 * Worded as `.count(...)` of a `ktFileContent { }` line is: `Too many` or `Missing`, then
 * `Count: 3 found, at most 2 allowed`.
 *
 * ## Example 1: three elements where a line allows two
 * ```kt
 * countViolation(found = 3, bounds, what = "elements", where = "the array at $.files", path = "$.files", location)
 * // Too many: elements / Count: 3 found, at most 2 allowed
 * ```
 *
 * @param what what is counted, in the plural, such as `elements` or `<item> elements`.
 * @param where what holds them, as the fix names it, such as `the array at $.files`.
 */
@InternalKatachiApi
public fun countViolation(found: Int, bounds: CountBounds, what: String, where: String, path: String, location: ContentLocation): ContentViolation? {
    val max = bounds.max
    return when {
        found < bounds.min -> ContentViolation(
            path = path,
            location = location,
            reasons = listOf(MISSING to what, COUNT to "$found found, at least ${bounds.min} expected"),
            howToFix = listOf(
                FileConstraintFix("Add ${bounds.min - found} more to $where"),
                FileConstraintFix("Or lower the minimum of the count(...) at ${bounds.declaredAt}"),
            ),
            declaredAt = bounds.declaredAt,
        )
        max != null && found > max -> ContentViolation(
            path = path,
            location = location,
            reasons = listOf(TOO_MANY to what, COUNT to "$found found, at most $max allowed"),
            howToFix = listOf(
                FileConstraintFix("Remove ${found - max} of them from $where"),
                FileConstraintFix("Or raise the maximum of the count(...) at ${bounds.declaredAt}"),
            ),
            declaredAt = bounds.declaredAt,
        )
        else -> null
    }
}

private fun String.escaped(): String = replace("\\", "\\\\").replace("\"", "\\\"")

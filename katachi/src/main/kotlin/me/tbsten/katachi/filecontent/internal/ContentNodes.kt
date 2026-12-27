package me.tbsten.katachi.filecontent.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintFix

/**
 * Where a node starts in the file, 1-based.
 *
 * ## Example 1: the location of a value on the third line
 * ```kt
 * ContentLocation(line = 3, column = 5)
 * ```
 */
@InternalKatachiApi
public data class ContentLocation(val line: Int, val column: Int)

/**
 * A parsed file: objects, arrays and scalars, each with where it starts.
 *
 * What a format module hands to [checkContent]. JSON and YAML map onto it directly; a format
 * with another shape writes its own check instead.
 *
 * ## Example 1: the tree of `{"name": "app"}`
 * ```kt
 * ContentObject(
 *     location = ContentLocation(1, 1),
 *     members = listOf(
 *         ContentMember("name", ContentLocation(1, 2), ContentScalar(ContentLocation(1, 9), ContentScalarKind.String, "app")),
 *     ),
 * )
 * ```
 */
@InternalKatachiApi
public sealed interface ContentNode {
    /** Where the node starts. */
    public val location: ContentLocation
}

/**
 * A mapping from keys to values, in the order the file wrote them. Keys may repeat; the check reports it.
 *
 * ## Example 1: an object with one member
 * ```kt
 * ContentObject(ContentLocation(1, 1), listOf(ContentMember("name", ContentLocation(1, 3), scalar)))
 * ```
 */
@InternalKatachiApi
public data class ContentObject(
    override val location: ContentLocation,
    val members: List<ContentMember>,
) : ContentNode

/**
 * One `key: value` of a [ContentObject].
 *
 * ## Example 1: the member `name`
 * ```kt
 * ContentMember("name", ContentLocation(1, 3), scalar)
 * ```
 */
@InternalKatachiApi
public data class ContentMember(val key: String, val keyLocation: ContentLocation, val value: ContentNode)

/**
 * A sequence of values.
 *
 * ## Example 1: an array of two values
 * ```kt
 * ContentArray(ContentLocation(1, 1), listOf(first, second))
 * ```
 */
@InternalKatachiApi
public data class ContentArray(
    override val location: ContentLocation,
    val items: List<ContentNode>,
) : ContentNode

/**
 * A string, number, boolean or null. [text] is the decoded string, or the number, boolean or `null` as written.
 *
 * ## Example 1: the string `app`
 * ```kt
 * ContentScalar(ContentLocation(1, 9), ContentScalarKind.String, "app")
 * ```
 */
@InternalKatachiApi
public data class ContentScalar(
    override val location: ContentLocation,
    val kind: ContentScalarKind,
    val text: String,
) : ContentNode

/**
 * What a [ContentScalar] is.
 *
 * ## Example 1: telling a number from a string
 * ```kt
 * if (scalar.kind == ContentScalarKind.Number) println(scalar.text)
 * ```
 */
@InternalKatachiApi
public enum class ContentScalarKind { String, Number, Boolean, Null }

/**
 * What a format's parser answers with: the tree, or why the text is not a file of that format.
 *
 * ## Example 1: a parser answering for broken text
 * ```kt
 * ContentParseResult.Invalid("Unexpected end of input", ContentLocation(4, 1))
 * ```
 */
@InternalKatachiApi
public sealed interface ContentParseResult {
    /**
     * The text parsed into [root].
     *
     * ## Example 1: a parsed file
     * ```kt
     * ContentParseResult.Parsed(root)
     * ```
     */
    public data class Parsed(val root: ContentNode) : ContentParseResult

    /**
     * The text is not a file of the format; [location] is where the parser gave up, or `null` when it cannot say.
     * [howToFix] and [label] replace the usual "fix the syntax" and `Invalid <format>` for a text that is not
     * broken but that the check cannot read (a YAML file of several documents).
     *
     * ## Example 1: text that stops in the middle of a value
     * ```kt
     * ContentParseResult.Invalid("Unexpected end of input", ContentLocation(4, 1))
     * ```
     */
    public data class Invalid(
        val message: String,
        val location: ContentLocation?,
        val howToFix: String? = null,
        val label: String? = null,
    ) : ContentParseResult
}

/**
 * One way a parsed file differs from what its block allows.
 *
 * [path] names where in the file (`$.dependencies.foo`, `$.items[2]`), so a failure can say what was
 * rejected as well as on which line. [declaredAt] is the line of the block the violation comes
 * from, which the report prints as `Declared at:`; without one the report names the block.
 *
 * ## Example 1: a key no line allows
 * ```kt
 * ContentViolation(
 *     path = "$.scripts",
 *     location = ContentLocation(7, 3),
 *     reasons = listOf("Not allowed" to "key \"scripts\""),
 *     howToFix = listOf(FileConstraintFix("Remove the key from the file")),
 *     declaredAt = line.declaredAt,
 * )
 * ```
 */
@InternalKatachiApi
public data class ContentViolation(
    val path: String,
    val location: ContentLocation,
    val reasons: List<Pair<String, String>>,
    val allowed: Pair<String, List<String>>? = null,
    val howToFix: List<FileConstraintFix> = emptyList(),
    val declaredAt: DeclarationSite? = null,
)

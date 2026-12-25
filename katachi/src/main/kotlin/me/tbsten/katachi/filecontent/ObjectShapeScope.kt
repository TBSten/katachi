package me.tbsten.katachi.filecontent

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.KatachiDsl

/**
 * What an object may hold: one line for each key it may have.
 *
 * ## Deny by default
 * A key no line allows is rejected, so an empty block allows only an empty object. [anythingElse]
 * is the way out: it lets every key no other line matches be.
 *
 * ## `allow` and `required`
 * [allow] lets a key be and [required] asks for it. Both take a block that says what the value is
 * ([ValueShapeScope]); without one the value may be anything. A block that is written and left
 * empty (`allow("name") { }`) is refused where it is declared, since it would say nothing.
 *
 * ## A key is a pattern
 * - The glob of a layout key and of a `ktFileContent { }` name: `*` is any run of characters, `?`
 *   one character, `[abc]` one of a list and `{a,b}` one of a few alternatives. Write `\` before
 *   one of them to take it literally.
 * - A [required] line whose key is a pattern asks for at least one key it matches.
 * - A key several lines match may have the value any of them allows.
 *
 * ## A key written twice
 * It is rejected whatever the lines say: a reader that keeps the last one silently drops the other.
 *
 * ## Example 1: the shape of a small config
 * ```kt
 * jsonFileContent {
 *     required("name") { string() }
 *     allow("version") { string() }
 *     allow("{dev,peer}Dependencies") {
 *         obj { allow("*") { string() } }
 *     }
 * }
 * ```
 *
 * ## Example 2: what a key nobody allowed is reported as
 * ```kt
 * // package.json: { "name": "app", "private": true }
 * jsonFileContent {
 *     required("name") { string() }
 *     allow("version")
 * }
 * // $.private: Not allowed: key "private" (Allowed here: name, version)
 * ```
 *
 * ## Example 3: patterns, and the keys nobody listed
 * ```kt
 * jsonFileContent {
 *     required("*_URL")           // at least one key such as API_URL
 *     allow("v?")                 // v1 and v2, not v10
 *     anythingElse { string() }   // any other key, as long as its value is a string
 * }
 * ```
 */
@KatachiDsl
@ExperimentalKatachiApi
public sealed interface ObjectShapeScope {
    /**
     * Lets the key [key] be, with a value that [value] describes.
     *
     * An object without the key is fine. Without [value] the key may hold anything.
     *
     * @param key the key, or a pattern of keys (`*`, `?`, `[abc]`, `{a,b}`).
     * @param value the shapes the value may take; omitted, any value.
     * @throws KatachiContentPatternException when [key] is not a pattern katachi reads.
     * @throws KatachiContentLineException when [value] is written and holds no line.
     */
    public fun allow(key: String, value: ValueShapeScope.() -> Unit = { anything() })

    /**
     * Asks for the key [key], with a value that [value] describes.
     *
     * An object without the key is reported as `Missing`. A [key] that is a pattern asks for at
     * least one key it matches, and lets every other key it matches be.
     *
     * ## Example 1: one of several keys must be there
     * ```kt
     * required("{main,module,exports}")   // a package.json with none of the three is reported
     * ```
     *
     * @param key the key, or a pattern of keys (`*`, `?`, `[abc]`, `{a,b}`).
     * @param value the shapes the value may take; omitted, any value.
     * @throws KatachiContentPatternException when [key] is not a pattern katachi reads.
     * @throws KatachiContentLineException when [value] is written and holds no line.
     */
    public fun required(key: String, value: ValueShapeScope.() -> Unit = { anything() })

    /**
     * Lets any key no other line matches be, with a value that [value] describes.
     *
     * The way out of deny by default, for an object whose keys cannot be listed. The keys the
     * other lines name are still held to those lines. A block holds one such line.
     *
     * ## Example 1: name what matters and let the rest be
     * ```kt
     * jsonFileContent {
     *     required("name") { string() }
     *     anythingElse()
     * }
     * ```
     *
     * @param value the shapes the value of such a key may take; omitted, any value.
     * @throws KatachiContentLineException when the block already has an `anythingElse`, or when
     *   [value] is written and holds no line.
     */
    public fun anythingElse(value: ValueShapeScope.() -> Unit = { anything() })
}

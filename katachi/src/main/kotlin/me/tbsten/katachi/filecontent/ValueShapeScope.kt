package me.tbsten.katachi.filecontent

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.KatachiDsl

/**
 * What one value may be: one line for each shape it may take.
 *
 * ## Several lines mean "one of these"
 * A value may take any shape a line of the block writes. `string(); number()` allows a string or a
 * number, and nothing else.
 *
 * ## No line means "anything"
 * `allow("tags")` and `allow("tags") { anything() }` are the same, so a key can be named without
 * saying what is under it.
 *
 * ## `obj { }` and `array { }` deny by default
 * Like the block they sit in, they allow nothing inside that no line allows: `obj { }` is an empty
 * object and `array()` an empty array.
 *
 * ## Example 1: a string or a number, and an object of strings
 * ```kt
 * jsonFileContent {
 *     allow("version") {
 *         string("*.*.*")
 *         number()
 *     }
 *     allow("scripts") {
 *         obj { allow("*") { string() } }
 *     }
 * }
 * ```
 *
 * ## Example 2: what a value of another shape is reported as
 * ```kt
 * // package.json: { "version": true }
 * jsonFileContent {
 *     allow("version") { string("*.*.*"); number() }
 * }
 * // $.version: Expected: a string matching "*.*.*" or a number / Found: a boolean true
 * ```
 *
 * ## Example 3: a fixed set of words, or nothing
 * ```kt
 * jsonFileContent {
 *     allow("type") { oneOf("module", "commonjs") }
 *     allow("license") { string(); nullValue() }
 * }
 * ```
 */
@KatachiDsl
@ExperimentalKatachiApi
public sealed interface ValueShapeScope {
    /**
     * The value is a string, optionally one [pattern] matches.
     *
     * ## Example 1: any string, and a string of a given form
     * ```kt
     * allow("name") { string() }
     * allow("version") { string("*.*.*") }   // "1.0.0", not "1.0"
     * ```
     *
     * @param pattern `*` (any run), `?` (one character), `[abc]` (one of a list) and `{a,b}` (one of them), as in a key.
     * @throws KatachiContentPatternException when [pattern] is not a pattern katachi reads.
     */
    public fun string(pattern: String = "*")

    /** The value is a number, whole or not. */
    public fun number()

    /** The value is `true` or `false`. */
    public fun boolean()

    /** The value is `null`. Written beside another line it makes a value optional: `string(); nullValue()`. */
    public fun nullValue()

    /**
     * The value is a string equal to one of [values], compared as written (no pattern).
     *
     * ## Example 1: one of two words
     * ```kt
     * allow("type") { oneOf("module", "commonjs") }
     * ```
     *
     * @throws KatachiContentLineException when [values] is empty.
     */
    public fun oneOf(vararg values: String)

    /** The value is anything, including an object or an array with whatever it holds. */
    public fun anything()

    /**
     * The value is an object that [block] describes, deny by default.
     *
     * ## Example 1: an object whose keys are free and whose values are strings
     * ```kt
     * allow("scripts") { obj { allow("*") { string() } } }
     * ```
     */
    public fun obj(block: ObjectShapeScope.() -> Unit)

    /**
     * The value is an array that [block] describes.
     *
     * Without `items { }` the array may hold no element, so `array()` alone is an empty array.
     *
     * ## Example 1: a list of strings
     * ```kt
     * allow("keywords") { array { items { string() } } }
     * ```
     */
    public fun array(block: ArrayShapeScope.() -> Unit = {})
}

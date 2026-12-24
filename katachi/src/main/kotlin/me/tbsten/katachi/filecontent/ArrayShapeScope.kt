package me.tbsten.katachi.filecontent

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.KatachiDsl

/**
 * What an array may hold: the shape of its elements, and how many there may be.
 *
 * ## Deny by default
 * An array with no [items] line may hold no element.
 *
 * ## Elements of several shapes
 * [items] is written once. A list whose elements differ writes the shapes as several lines inside
 * it, and each element may take any of them.
 *
 * ## What is refused where the block is declared
 * A second [items] or a second [count] in one block, an [items] whose `{ }` is empty, and a
 * [count] no number satisfies (`count(5..2)`, a negative minimum) or that names no bound.
 *
 * ## Example 1: one to five strings
 * ```kt
 * jsonFileContent {
 *     allow("keywords") {
 *         array {
 *             items { string() }
 *             count(1..5)
 *         }
 *     }
 * }
 * ```
 *
 * ## Example 2: a list of strings and objects
 * ```kt
 * // "files": ["README.md", { "path": "dist" }, 3]
 * allow("files") {
 *     array {
 *         items {
 *             string()
 *             obj { required("path") { string() } }
 *         }
 *     }
 * }
 * // $.files[2]: Expected: a string or an object / Found: a number 3
 * ```
 *
 * ## Example 3: a file whose top level is a list
 * ```kt
 * jsonFileContent {
 *     array { items { obj { required("id") { number() } } } }
 * }
 * ```
 */
@KatachiDsl
@ExperimentalKatachiApi
public sealed interface ArrayShapeScope {
    /**
     * Each element has one of the shapes [value] describes.
     *
     * @param value the shapes an element may take, one line each.
     * @throws KatachiContentLineException when the block already has an `items { }`, or when [value] writes no shape.
     */
    public fun items(value: ValueShapeScope.() -> Unit)

    /**
     * The array holds a number of elements in [range].
     *
     * ## Example 1: one to five elements, and exactly three
     * ```kt
     * array { items { string() }; count(1..5) }
     * array { items { number() }; count(3..3) }
     * // $.keywords: Too many: elements / Count: 6 found, at most 5 allowed
     * ```
     *
     * @param range the fewest and the most elements, both included.
     * @throws KatachiContentLineException when the block already has a `count(...)`, or when no
     *   number of elements is in [range] (an empty range, a negative minimum, a maximum of zero).
     */
    public fun count(range: IntRange)

    /**
     * The array holds at least [min] and at most [max] elements; a bound left out asks nothing.
     *
     * The same line as `.count(min = , max = )` of a `ktFileContent { }` line.
     *
     * ## Example 1: at least one element, and at most ten
     * ```kt
     * array { items { string() }; count(min = 1) }
     * array { items { string() }; count(max = 10) }
     * // $.keywords: Missing: elements / Count: 0 found, at least 1 expected
     * ```
     *
     * @param min the fewest elements, or `null` for no minimum.
     * @param max the most elements, or `null` for no maximum.
     * @throws KatachiContentLineException when the block already has a `count(...)`, when both
     *   bounds are left out, or when no number of elements satisfies them.
     */
    public fun count(min: Int? = null, max: Int? = null)
}

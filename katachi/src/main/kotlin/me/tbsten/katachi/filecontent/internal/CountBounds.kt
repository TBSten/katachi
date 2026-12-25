package me.tbsten.katachi.filecontent.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.filecontent.KatachiContentLineException

/**
 * How many of something a `count(...)` line asks for, read once when the line is declared.
 *
 * A bound left out asks nothing: [min] is then zero and [max] is `null`.
 *
 * ## Example 1: the bounds of `count(1..5)` and of `count(min = 2)`
 * ```kt
 * val some = countBounds("count(1..5)", min = 1, max = 5, DeclarationSite.capture())
 * (6 in some) shouldBe false
 * val open = countBounds("count(min = 2)", min = 2, max = null, DeclarationSite.capture())
 * (100 in open) shouldBe true
 * ```
 *
 * @property min the fewest, zero when the line names none.
 * @property max the most, or `null` when the line names none.
 * @property declaredAt the line that wrote the count.
 */
@InternalKatachiApi
public class CountBounds internal constructor(public val min: Int, public val max: Int?, public val declaredAt: DeclarationSite) {
    /** Whether [found] is within the bounds. */
    public operator fun contains(found: Int): Boolean = found >= min && (max == null || found <= max)
}

/**
 * Reads the bounds of a `count(...)` line, refusing one that asks nothing or that no number satisfies.
 *
 * The refusals are those of `.count(...)` on a `ktFileContent { }` line: neither bound, a negative
 * minimum, a maximum below one, and a maximum below the minimum (an empty range such as `5..2`).
 *
 * ## Example 1: the bounds of a range
 * ```kt
 * val bounds = countBounds("count(1..5)", min = 1, max = 5, DeclarationSite.capture())
 * ```
 *
 * @param written the line as the report shows it, such as `count(1..5)`.
 * @throws KatachiContentLineException when the line asks nothing or cannot be satisfied.
 */
@InternalKatachiApi
public fun countBounds(written: String, min: Int?, max: Int?, declaredAt: DeclarationSite): CountBounds {
    if (min == null && max == null) {
        refuseLine(
            written,
            "count asks how many there are, and with no bound it asks nothing. " +
                "Write a range such as count(2..10), or count(min = 2), count(max = 10), or remove it.",
            declaredAt,
        )
    }
    if ((min ?: 0) < 0 || (max != null && (max < 1 || max < (min ?: 0)))) {
        refuseLine(
            written,
            "No number satisfies it: a count has a minimum of zero or more and a maximum of one or more that is " +
                "not below the minimum. Write a range such as count(2..10).",
            declaredAt,
        )
    }
    return CountBounds(min ?: 0, max, declaredAt)
}

/**
 * Refuses a line of a content block that means nothing as written.
 *
 * For a format module, whose own lines are refused the way the shared ones are.
 *
 * ## Example 1: refuse a heading level Markdown does not have
 * ```kt
 * refuseLine("allowHeading(7)", "A heading has a level from 1 to 6.", DeclarationSite.capture())
 * ```
 *
 * @throws KatachiContentLineException always.
 */
@InternalKatachiApi
public fun refuseLine(line: String, problem: String, declaredAt: DeclarationSite): Nothing =
    throw KatachiContentLineException(line, problem, declaredAt)

/**
 * Refuses the second of two lines a block holds only one of.
 *
 * ## Example 1: a second `anythingElse` in one block
 * ```kt
 * refuseWrittenTwice("anythingElse", firstAt, DeclarationSite.capture())
 * ```
 *
 * @param line the line as the report shows it.
 * @param firstAt where the first one was written.
 * @throws KatachiContentLineException always.
 */
@InternalKatachiApi
public fun refuseWrittenTwice(line: String, firstAt: DeclarationSite, declaredAt: DeclarationSite): Nothing =
    refuseLine(line, "It is written twice in one block (first at $firstAt). Keep one, with everything it asks for.", declaredAt)

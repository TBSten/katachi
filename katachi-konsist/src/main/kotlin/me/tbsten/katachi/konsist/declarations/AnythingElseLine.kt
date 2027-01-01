package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.AnythingElseLineBuilder

/**
 * An `allow(..., anythingElse)` line just written.
 *
 * ## Example 1: one class named after the file, plus at most ten private declarations
 * ```kt
 * ktFileContent {
 *     `package`("**")
 *
 *     allow(`class`, fileName) { allow(anythingElse) }
 *     allow(private, anythingElse).count(0..10)
 * }
 * ```
 *
 * @see AnythingElseAllow
 */
@ExperimentalKatachiApi
public class AnythingElseLine internal constructor(
    internal val line: AnythingElseLineBuilder,
) {
    /**
     * Asks the line to let a number of declarations in [range] through: those of the list that no other line matches.
     *
     * A declaration another line allows is not counted, and neither are the members of the declarations that are. Two
     * `anythingElse` lines that both let a declaration through both count it. A lower bound asks for that many, as with
     * [TypeLine.count].
     *
     * ## Example 1: what is counted, and what is not
     * ```kt
     * allow(private, `val`, "logger")           // not counted: this line allows it
     * allow(private, anythingElse).count(0..10) // every other private declaration, whatever its kind
     * ```
     *
     * @throws KatachiKtFileContentLineException when written twice, or when no number of declarations is in [range]
     *   (an empty range, a negative minimum, or a maximum below one).
     */
    public fun count(range: IntRange): AnythingElseLine {
        line.writeCount(range)
        return this
    }

    /**
     * [count] with a bound on one side or both: `.count(min = 3)` is three or more, `.count(max = 2)` is none to two.
     *
     * @throws KatachiKtFileContentLineException when no bound is written, when written twice, or when no number of
     *   declarations is in the bounds.
     */
    public fun count(min: Int? = null, max: Int? = null): AnythingElseLine {
        line.writeCount(min, max)
        return this
    }

    /** The line as written so far. */
    override fun toString(): String = line.text
}

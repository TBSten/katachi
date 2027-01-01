package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem

// ensureWritable runs before the count is read, with the call as written: a line that takes no count says so whatever the bounds are.
internal class CountBuilder(
    private val problem: (KtFileContentLineProblem, written: String) -> KatachiKtFileContentLineException,
    private val ensureWritable: (written: String) -> Unit,
) {
    var rule: CountRule? = null
        private set

    fun write(range: IntRange) {
        if (range.isEmpty()) throw problem(KtFileContentLineProblem.CountOutOfRange, "${range.first}..${range.last}")
        write(range.first, range.last, ".count(${range.first}..${range.last})")
    }

    fun write(min: Int?, max: Int?) {
        if (min == null && max == null) throw problem(KtFileContentLineProblem.CountWithoutBounds, "")
        val written = listOfNotNull(min?.let { "min = $it" }, max?.let { "max = $it" }).joinToString(", ")
        write(min, max, ".count($written)")
    }

    private fun write(min: Int?, max: Int?, rendered: String) {
        ensureWritable(rendered)
        if (rule != null) throw problem(KtFileContentLineProblem.DetailWrittenTwice, "count")
        if ((min != null && min < 0) || (max != null && (max < 1 || (min != null && max < min)))) {
            throw problem(KtFileContentLineProblem.CountOutOfRange, rendered)
        }
        rule = CountRule(min, max, rendered)
    }

    override fun toString(): String = "CountBuilder(${rule?.rendered.orEmpty()})"
}

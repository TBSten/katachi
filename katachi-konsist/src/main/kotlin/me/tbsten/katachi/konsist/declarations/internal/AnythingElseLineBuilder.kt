package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException

internal class AnythingElseLineBuilder(
    private val session: EvaluationSession,
    private val alternatives: List<ModifierSet>,
    private val declaredAt: DeclarationSite,
) : DeclarationListEntryBuilder {
    private val count = CountBuilder(
        problem = { problem, written -> KatachiKtFileContentLineException(problem, text, declaredAt, parameter = written) },
        ensureWritable = { session.ensureOpen { text } },
    )

    val text: String get() = renderAnythingElseLine(alternatives, prohibited = false, count = count.rule)

    fun writeCount(range: IntRange): Unit = count.write(range)

    fun writeCount(min: Int?, max: Int?): Unit = count.write(min, max)

    override fun build(): AnythingElseRule = AnythingElseRule(alternatives, declaredAt, count.rule)

    override fun toString(): String = "AnythingElseLineBuilder($text)"
}

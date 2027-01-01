package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem
import me.tbsten.katachi.konsist.declarations.KtFileContentPatternKind

// A line goes only into the list of the block whose vocabulary made it, and only while that block is the innermost one running:
// otherwise a value kept in a variable would put a line into another block, or an ended run, unnoticed.
internal class EvaluationSession(val input: EvaluationInput) {
    private var current: DeclarationListBuilder? = null
    private var closed = false

    val patterns: PatternCache get() = input.patterns

    val values: ValueTraces = ValueTraces()

    val isOpen: Boolean get() = !closed

    fun ensureOpen(line: () -> String) {
        if (isOpen) return
        throw KatachiKtFileContentLineException(KtFileContentLineProblem.OutsideItsBlock, line(), DeclarationSite.capture())
    }

    fun isCurrent(list: DeclarationListBuilder): Boolean = !closed && current === list

    fun <T> within(list: DeclarationListBuilder, body: () -> T): T {
        val outer = current
        current = list
        try {
            return body()
        } finally {
            current = outer
        }
    }

    fun failOnDanglingValues() {
        val dangling = values.firstDangling() ?: return
        throw KatachiKtFileContentLineException(KtFileContentLineProblem.DanglingModifiers, dangling.text(), dangling.declaredAt)
    }

    fun close() {
        closed = true
        current = null
    }

    override fun toString(): String = "EvaluationSession($input, open=$isOpen)"
}

internal sealed interface DeclarationListEntryBuilder {
    fun build(): DeclarationListEntry
}

private class WrittenEntry(private val entry: DeclarationListEntry) : DeclarationListEntryBuilder {
    override fun build(): DeclarationListEntry = entry
}

internal class DeclarationListBuilder(
    val session: EvaluationSession,
    val placement: Placement,
    val declaredAt: DeclarationSite,
) {
    private val entries = mutableListOf<DeclarationListEntryBuilder>()

    fun declare(raw: List<Shape>, prohibited: Boolean, required: Boolean, name: String): DeclarationLineBuilder {
        val line = renderDeclaration(raw, name, prohibited)
        ensureCurrent(line)
        val declaredAt = DeclarationSite.capture()
        val nameRule = session.patterns.nameRule(name, KtFileContentPatternKind.Name)
        val shapes = validatedShapes(raw, placement, line, declaredAt)
        return DeclarationLineBuilder(this, shapes, nameRule, prohibited, required, declaredAt).also { entries += it }
    }

    fun addAnythingElse(alternatives: List<ModifierSet>, prohibited: Boolean) {
        val line = renderAnythingElseLine(alternatives, prohibited)
        ensureCurrent(line)
        val declaredAt = DeclarationSite.capture()
        if (prohibited) throw KatachiKtFileContentLineException(KtFileContentLineProblem.AnythingElseAfterNot, line, declaredAt)
        val kept = validatedAnythingElse(alternatives, placement, line, declaredAt)
        entries += WrittenEntry(AnythingElseRule(kept, declaredAt))
    }

    fun ensureCurrent(line: String) {
        if (session.isCurrent(this)) return
        throw KatachiKtFileContentLineException(KtFileContentLineProblem.OutsideItsBlock, line, DeclarationSite.capture())
    }

    fun build(): DeclarationListRules = DeclarationListRules(placement, entries.map { it.build() }, declaredAt)

    override fun toString(): String = "DeclarationListBuilder($placement, ${entries.size} lines)"
}

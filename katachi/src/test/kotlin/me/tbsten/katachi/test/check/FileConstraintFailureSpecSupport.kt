package me.tbsten.katachi.test.check

import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.processor.ArchitectureProcessNoArgContext
import me.tbsten.katachi.processor.ArchitectureProcessorNoArg

/**
 * What happens when a constraint cannot answer at all.
 *
 * Every case here ends the same way — one `[UncheckedFileConstraint]` with `reason=Failed`, and
 * every other constraint, check and violation of the run still reported. That is the rule
 * errors.md states per file, applied one level up: if this one fails, the neighbour can still
 * answer, so the neighbour must still be asked.
 *
 * What a satisfied or unsatisfied constraint does is [FileConstraintCheckSpec]'s; the exact text of
 * these blocks is [FileConstraintReportSpec]'s.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.check` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまう。
 */

/** A check outside katachi that is broken rather than failing: it throws instead of answering. */
internal class ThrowingProcessor(private val failure: () -> Throwable) :
    ArchitectureProcessorNoArg<List<Violation>> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<List<Violation>> =
        throw failure()
}

package me.tbsten.katachi.test.check

import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.ViolationKind
import me.tbsten.katachi.check.internal.BaselineEnvironment
import me.tbsten.katachi.processor.ArchitectureProcessNoArgContext
import me.tbsten.katachi.processor.ArchitectureProcessorNoArg

private const val PROPERTY = "katachi.maxViolations"

/** An environment whose only system property is `-Dkatachi.maxViolations=[value]`, when given. */
internal class Environment(value: String?) {
    val printed: MutableList<String> = mutableListOf()
    val environment: BaselineEnvironment = BaselineEnvironment(
        systemProperty = { name -> value.takeIf { name == PROPERTY } },
        standardError = { printed += it },
    )
}

internal class BudgetWarning(override val path: String) : Violation {
    override val label: String get() = "BudgetWarning"
    override val kind: ViolationKind get() = ViolationKind.Ambiguous
    override val severity: Severity get() = Severity.Warning
}

/** A check outside katachi that reports [count] warnings and nothing else. */
internal class WarningsCheck(private val count: Int) : ArchitectureProcessorNoArg<List<Violation>> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<List<Violation>> =
        runCatching { List(count) { BudgetWarning("docs/w$it.md") } }
}

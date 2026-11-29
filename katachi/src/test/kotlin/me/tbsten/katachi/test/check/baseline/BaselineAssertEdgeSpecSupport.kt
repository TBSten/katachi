package me.tbsten.katachi.test.check.baseline

import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.ViolationKind
import me.tbsten.katachi.check.internal.BaselineEnvironment
import me.tbsten.katachi.check.internal.BaselineRuns

/** A violation whose kind and severity a spec chooses, to reach the branches read off those two. */
internal class KindedViolation(
    override val path: String,
    override val kind: ViolationKind,
    override val severity: Severity,
) : Violation {
    override val label: String get() = "Kinded"
}

/** An environment whose two system properties are given as raw strings. */
internal fun rawEnvironment(
    store: MemoryBaselineStore,
    update: String? = null,
    prune: String? = null,
    standardError: MutableList<String>,
): BaselineEnvironment = BaselineEnvironment(
    store = store,
    systemProperty = { key ->
        when (key) {
            "katachi.baseline.update" -> update
            "katachi.baseline.prune" -> prune
            else -> null
        }
    },
    environmentVariable = { null },
    standardError = { standardError += it },
    runs = BaselineRuns(),
)

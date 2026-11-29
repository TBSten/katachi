package me.tbsten.katachi.test.check.baseline

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.internal.BaselineEnvironment
import me.tbsten.katachi.check.internal.assertWith
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.repositoryOf
import me.tbsten.katachi.test.dsl.files.FakeFileSystem

/** A definition that allows `README.md` and nothing else. The baseline file is not declared. */
private fun definition(path: String = "katachi-baseline.json"): Architecture = architectureOf {
    baseline(path)
    "Readme".role { layout { "README.md".file() } }
}

private fun treeWith(vararg extra: String): FakeFileSystem = repositoryOf {
    "README.md"()
    for (path in extra) path()
}

private fun Architecture.run(
    tree: FakeFileSystem,
    environment: BaselineEnvironment,
    vararg checks: ArchitectureProcessor<Unit, List<Violation>>,
): List<Violation> = assertWith(tree, checks.toList(), 10, environment)

/** Continues [BaselineAssertEdgeSpec]. */
class BaselineAssertEdgePart2Spec : FreeSpec({
    "Warning は台帳に入らない" {
        val store = MemoryBaselineStore()
        val check = ScriptedCheck(listOf(ForeignViolation("w.kt", severity = Severity.Warning)))

        definition().run(treeWith(), environmentOf(store, update = true), check)

        store.files[BASELINE_FILE]!! shouldNotContain "w.kt"
    }
})

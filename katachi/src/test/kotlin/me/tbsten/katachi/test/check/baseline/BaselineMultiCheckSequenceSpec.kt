package me.tbsten.katachi.test.check.baseline

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import kotlin.random.Random
import me.tbsten.katachi.check.KatachiArchitectureAssertionError
import me.tbsten.katachi.check.KatachiBaselineCheckConflictException
import me.tbsten.katachi.check.KatachiBaselineNotFoundException
import me.tbsten.katachi.check.StaleBaselineEntry
import me.tbsten.katachi.check.UncheckedCheck
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.internal.BaselineKey
import me.tbsten.katachi.check.internal.BaselineLedger
import me.tbsten.katachi.check.internal.BaselineRuns
import me.tbsten.katachi.check.internal.assertWith
import me.tbsten.katachi.check.internal.renderBaseline
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.repositoryOf
import me.tbsten.katachi.test.pbt.pbtSeed
import me.tbsten.katachi.test.pbt.pbtTrials

private val checkNames = listOf(SCRIPTED, OTHER_SCRIPTED)

private fun Seen.describe(): String = "[${violation().label}] $path"

private fun counts(items: List<Pair<String, BaselineKey?>>): Map<BaselineKey, Int> =
    items.mapNotNull { it.second }.groupingBy { it }.eachCount()

private fun ranNames(checks: Set<Int>): Set<String> = checks.map { checkNames[it] }.toSet() + LAYOUT

private fun describe(violations: List<Violation>): List<String> = violations
    .filterNot { it is UncheckedCheck }
    .map { if (it is StaleBaselineEntry) "[StaleBaselineEntry] ${it.path} ${it.rule} ${it.allowed} ${it.found}" else "[${it.label}] ${it.path}" }
    .sorted()

private val definition: Architecture = architectureOf {
    baseline()
    "Readme".role { layout { "README.md".file() } }
    "BaselineFile".role { layout { "katachi-baseline.json".file() } }
}

class BaselineMultiCheckSequenceSpec : FreeSpec({
    "複数の check・キーの型・Warning・投げる check・設定違いの分割を混ぜても、モデルと結果が一致する" {
        // `-Pkatachi.pbt.scale=N` runs N times as many sequences, `-Pkatachi.pbt.seed=N` starts from another seed.
        val firstSeed = pbtSeed(0L)
        repeat(pbtTrials(300)) { trial ->
            val seed = firstSeed + trial
            val random = Random(seed)
            val steps = List(14) { randomStep(random) }
            val store = MemoryBaselineStore()
            val project = Project()
            var ledger: Map<BaselineKey, Int>? = null

            fun checksFor(ran: Set<Int>, broken: Boolean): List<ArchitectureProcessor<Unit, List<Violation>>> = buildList {
                if (0 in ran) add(ScriptedCheck(project.found.filter { it.check == 0 }.map { it.violation() }))
                if (1 in ran) add(OtherScriptedCheck(project.found.filter { it.check == 1 }.map { it.violation() }))
                if (broken) add(ThrowingScriptedCheck())
            }

            fun tree() = repositoryOf {
                "README.md"()
                for (file in project.files) file()
                // Once written, the baseline is a file of the project; it is declared above.
                if (store.files.containsKey(BASELINE_FILE)) "katachi-baseline.json"()
            }

            fun actual(
                ran: Set<Int>,
                broken: Boolean = false,
                update: Boolean = false,
                prune: Boolean = false,
                checks: List<ArchitectureProcessor<Unit, List<Violation>>> = checksFor(ran, broken),
                runs: BaselineRuns = BaselineRuns(),
            ): Verdict = try {
                definition.assertWith(tree(), checks, 10, environmentOf(store, update = update, prune = prune, runs = runs))
                Verdict.Green
            } catch (failure: KatachiArchitectureAssertionError) {
                Verdict.Failed(describe(failure.violations))
            } catch (_: KatachiBaselineNotFoundException) {
                Verdict.NotFound
            }

            for ((index, step) in steps.withIndex()) {
                withClue("seed=$seed step=$index steps=$steps found=${project.found} files=${project.files} ledger=$ledger") {
                    when (step) {
                        is Step.Add -> project.found += step.found
                        is Step.Fix -> if (project.found.isNotEmpty()) project.found.removeAt(step.index % project.found.size)
                        // A line moving never changes a key.
                        is Step.Shift -> if (project.found.isNotEmpty()) {
                            val at = step.index % project.found.size
                            project.found[at] = project.found[at].copy(line = step.line)
                        }
                        is Step.Touch -> if (!project.files.add(step.file)) project.files.remove(step.file)
                        is Step.Split -> {
                            // One check class, two assert calls, two halves of what it reports.
                            val mine = project.found.filter { it.check == 0 }.shuffled(Random(step.seed))
                            val first = mine.take(mine.size / 2)
                            val second = mine.drop(mine.size / 2)
                            val runs = BaselineRuns()
                            actual(setOf(0), checks = listOf(ScriptedCheck(first.map { it.violation() })), runs = runs)
                            val same = counts(first.map { "" to it.key() }) == counts(second.map { "" to it.key() })
                            val secondRun = { actual(setOf(0), checks = listOf(ScriptedCheck(second.map { it.violation() })), runs = runs) }
                            if (same) secondRun() else shouldThrow<KatachiBaselineCheckConflictException> { secondRun() }
                        }
                        is Step.Run -> {
                            val known = ledger
                            val items = project.items(step.checks)
                            when {
                                step.mode == "normal" -> actual(step.checks, step.broken) shouldBe
                                    (if (known == null) Verdict.NotFound else baselineMultiCheckSequenceExpectedRun(known, project, step.checks, step.broken))
                                step.mode == "prune" && known == null -> actual(step.checks, step.broken, prune = true) shouldBe Verdict.NotFound
                                step.broken -> {
                                    // A partial run writes nothing and reports everything it saw.
                                    val before = store.files[BASELINE_FILE]
                                    actual(step.checks, broken = true, update = step.mode == "update", prune = step.mode == "prune") shouldBe
                                        Verdict.Failed(items.map { it.first }.sorted())
                                    store.files[BASELINE_FILE] shouldBe before
                                }
                                step.mode == "update" -> {
                                    val ran = ranNames(step.checks)
                                    val updated = (known ?: emptyMap()).filterKeys { it.check !in ran } + counts(items)
                                    actual(step.checks, update = true) shouldBe Verdict.Green
                                    ledger = updated
                                    store.files[BASELINE_FILE] shouldBe renderBaseline(BaselineLedger(updated))
                                    // Idempotent, and green for the same checks right after.
                                    actual(step.checks, update = true) shouldBe Verdict.Green
                                    store.files[BASELINE_FILE] shouldBe renderBaseline(BaselineLedger(updated))
                                    actual(step.checks) shouldBe Verdict.Green
                                }
                                else -> {
                                    val ran = ranNames(step.checks)
                                    val found = counts(items)
                                    val pruned = known!!
                                        .mapValues { (key, allowed) -> if (key.check in ran) minOf(allowed, found[key] ?: 0) else allowed }
                                        .filterValues { it > 0 }
                                    actual(step.checks, prune = true) shouldBe baselineMultiCheckSequenceExpectedRun(pruned, project, step.checks, broken = false)
                                    ledger = pruned
                                    store.files[BASELINE_FILE] shouldBe renderBaseline(BaselineLedger(pruned))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
})

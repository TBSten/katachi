package me.tbsten.katachi.intellij.uitest.pbt

import kotlinx.coroutines.CompletableDeferred
import me.tbsten.katachi.intellij.data.gradle.GradleRunOutcome
import me.tbsten.katachi.intellij.model.ConflictChoice
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.presentation.GenerationState
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.KatachiScreenState
import me.tbsten.katachi.intellij.presentation.shownParametersOf
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.FakeRun
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.ScenarioHarness

/**
 * The Gradle and the conflict dialog a [ScreenMachine] scripts: how the next load and the next `katachiTemplate` run end
 * ([Op.NextLoad], [Op.NextRun]), what the conflict dialog answers ([Op.ConflictAnswer]), and the gates a slow one waits on
 * until [Op.Release]. It also keeps what the runs broke, read by the machine after each step ([runViolations]).
 */
internal class ScreenGradleScript(
    private val harness: ScenarioHarness,
    /** The definition on disk: what the next load writes. */
    private val disk: () -> World,
    private val reached: MutableMap<String, Int>,
) {
    var nextLoad = RunOutcome.Normal
    var nextRun = RunOutcome.Normal
    var conflictChoice = ConflictChoice.Stop
    var conflictWaits = false
    private val gates = mutableListOf<CompletableDeferred<Unit>>()

    /** What the `katachiTemplate` runs broke since the machine started. */
    val runViolations = mutableListOf<String>()

    /** How many runs the generation on screen was planned as (set invariant (c)); `null` when it is not known (a load was waited for). */
    private var plannedRuns: Int? = null

    /** `katachiTemplate` runs of the generation on screen, by template; reset when one starts. */
    private val runsOfGeneration = mutableMapOf<String, MutableList<String>>()

    /** Puts this script in place of the harness's Gradle and conflict dialog. */
    fun install() {
        harness.loadOverride = ::loadRun
        harness.katachi.override = { args, _ -> templateRun(args) }
        harness.effects.conflictAnswer = {
            val choice = conflictChoice
            if (conflictWaits) gate().await()
            choice
        }
    }

    /** Opens every gate a build or the dialog waits on. */
    fun releaseGates() {
        gates.forEach { it.complete(Unit) }
        gates.clear()
    }

    /** Before [intents] are dispatched on [before]: a generation that starts begins a new count of runs and a new plan. */
    fun beforeIntents(before: KatachiScreenState, intents: List<KatachiIntent>) {
        if (before.generation !is GenerationState.Running && KatachiIntent.Generate in intents) runsOfGeneration.clear()
        if (before.generation == null && KatachiIntent.Generate in intents) {
            plannedRuns = plannedRunsOf(before)
            val checked = before.rows.filter { before.form.isSelected(it.id) && it.template.detail != null }
            if (checked.any { it.template.set != null } && checked.any { it.template.set == null }) reached.merge("set generated with templates", 1, Int::plus)
        }
    }

    /** Set invariant (c): the planned runs of a generation against the report it ends with; nothing is said while the plan is unknown. */
    fun generationPlanViolationsOf(after: KatachiScreenState): List<String> {
        val generation = after.generation
        if (generation == null) plannedRuns = null
        if (generation is GenerationState.Running && generation.waitingForLoad) plannedRuns = null
        val planned = plannedRuns ?: return emptyList()
        if (generation !is GenerationState.Finished) return emptyList()
        plannedRuns = null
        return reportViolationsOf(generation.report, planned, after)
    }

    private fun loadRun(): FakeRun {
        val writes = disk().modules.associate { it.module.templateDescriptionJson to it.json }
        val outcome = nextLoad.also { nextLoad = RunOutcome.Normal }
        return when (outcome) {
            RunOutcome.Normal -> FakeRun(writes = writes)
            RunOutcome.Fails -> FakeRun(ContractFixtures.outputLines("compile-failure", ROOT), GradleRunOutcome.Failed)
            RunOutcome.Waits -> FakeRun(writes = writes, gate = gate())
        }
    }

    /**
     * A `katachiTemplate` run: only while a generation runs, only for its rows, and a template runs
     * a second time only to overwrite after the conflict dialog.
     */
    private fun templateRun(args: Map<String, String>): FakeRun? {
        // Several checked rows of the same module run together, `--arg template=` comma joined
        // (design draft section 6, "IDE の複数選択").
        val template = args.getValue("template")
        val specifiers = template.split(",")
        val running = harness.state.generation as? GenerationState.Running
        if (running == null) {
            runViolations += "katachiTemplate ran for $template without a generation on screen"
        } else {
            val runningSpecifiers = running.rows.map { it.template }.toSet()
            if (specifiers.any { it !in runningSpecifiers }) {
                runViolations += "katachiTemplate ran for $template, which is not among the generating rows ${running.rows.map { it.template }}"
            }
        }
        for (specifier in specifiers) captureViolationOf(specifier, specifiers, args)?.let { runViolations += it }
        val moduleRows = harness.state.rows.filter { it.module.taskPath(KatachiModule.TEMPLATE_TASK) == harness.katachi.currentTaskPath }
        setRunViolationOf(moduleRows, specifiers, args)?.let { runViolations += it }
        if (moduleRows.any { it.template.template in specifiers && it.template.set != null }) reached.merge("set run", 1, Int::plus)
        val runs = runsOfGeneration.getOrPut("${harness.katachi.currentTaskPath} $template") { mutableListOf() }
        runs += args.getValue("onExisting")
        if (runs.size > 2 || (runs.size == 2 && runs[1] != "overwrite")) {
            runViolations += "katachiTemplate ran for $template $runs in one generation"
        }
        val outcome = nextRun.also { nextRun = RunOutcome.Normal }
        return when (outcome) {
            RunOutcome.Normal -> null
            RunOutcome.Fails -> FakeRun(ContractFixtures.outputLines("unknown-arg", ROOT), GradleRunOutcome.Failed)
            RunOutcome.Waits -> FakeRun(gate = gate())
        }
    }

    /**
     * Every capture of the running template reaches the run as `--arg`, and only a value that is one
     * directory level: whichever order the fields were filled in.
     *
     * The rows of one module run together and a run carries one value per name (design draft
     * section 6 "IDE の複数選択"), so the value is the field of the first row of the run, in list
     * order, that shows a field of that name: the template's own field, unless the user unlinked it
     * from a row above.
     */
    private fun captureViolationOf(template: String, specifiers: List<String>, args: Map<String, String>): String? {
        val runRows = harness.state.rows.filter {
            it.template.template in specifiers && it.module.taskPath(KatachiModule.TEMPLATE_TASK) == harness.katachi.currentTaskPath
        }
        val row = runRows.firstOrNull { it.template.template == template } ?: return null
        for (capture in row.template.detail?.captures.orEmpty()) {
            val sent = args[capture.name] ?: return "katachiTemplate ran for $template without its capture ${capture.name}: $args"
            val decides = runRows.firstOrNull { other ->
                val detail = other.template.detail ?: return@firstOrNull false
                shownParametersOf(detail, harness.state.form.inputsOf(other.id)).any { it.name == capture.name }
            } ?: row
            val typed = harness.state.form.inputOf(FieldId(decides.id, capture.name))
            if (sent != typed) {
                val whose = if (decides == row) "the field holds" else "the field of ${decides.template.template}, first in the run, holds"
                return "katachiTemplate ran for $template with ${capture.name}=\"$sent\", $whose \"$typed\""
            }
            if (sent.isBlank() || '/' in sent || '\\' in sent || sent.trim() == "." || sent.trim() == "..") {
                return "katachiTemplate ran for $template with ${capture.name}=\"$sent\", which is not one directory level"
            }
        }
        return null
    }

    private fun gate(): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { gates += it }
}

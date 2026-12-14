package me.tbsten.katachi.intellij.uitest.pbt

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.KatachiScreenState
import me.tbsten.katachi.intellij.presentation.KatachiUiState
import me.tbsten.katachi.intellij.presentation.uiStateOf
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.ScenarioHarness
import me.tbsten.katachi.intellij.uitest.DockSize
import me.tbsten.katachi.intellij.uitest.renderToolWindow
import me.tbsten.katachi.intellij.uitest.writePng
import java.io.File

/**
 * Drives the real ViewModel (over [ScenarioHarness]'s fakes) through [Op]s on one thread, in a
 * fixed order: every coroutine runs on a [ManualDispatcher] that the machine drains after each
 * step, and every "slow" build or dialog waits on a gate that only [Op.Release] opens. The same
 * sequence therefore always plays the same way, which is what lets kotest shrink it.
 *
 * After each step it checks the invariants and, when [render] is set, draws the new screen at both
 * [DockSize]s as the tool window would, worded in [language].
 *
 * ```kotlin
 * ScreenMachine(catalog, render = true).use { it.run(ops) }
 * ```
 */
internal class ScreenMachine(
    private val catalog: Catalog,
    private val render: Boolean,
    private val language: ScreenLanguage = ScreenLanguage.Japanese,
) : AutoCloseable {
    private val dispatcher = ManualDispatcher()
    private val escaped = mutableListOf<Throwable>()
    private val scope = CoroutineScope(dispatcher + SupervisorJob() + CoroutineExceptionHandler { _, e -> escaped += e })

    /** What the steps reached, for the coverage report: counts by kind of step and of state. */
    val reached: MutableMap<String, Int> = sortedMapOf()
    private val candidates = ScreenCandidateDisk(reached)
    private val harness = ScenarioHarness(
        scope,
        ioDispatcher = dispatcher,
        candidateLister = candidates.lister,
        candidateSettle = { candidates.settle() },
    )
    /** The definition on disk: what the next load writes and the next sync reports. */
    private var disk: World = catalog.initial
    private val gradle = ScreenGradleScript(harness, { disk }, reached)

    private val trace = mutableListOf<String>()
    private var lastDrawn: KatachiUiState? = null

    /** Renders drawn, for the timing report. */
    var renders: Int = 0
        private set

    /** The first thing wrong in a state between two resumptions of this step, which no step boundary shows. */
    private var midStep: String? = null

    init {
        dispatcher.afterTask = {
            if (midStep == null) midStep = stateViolationsOf(harness.state).firstOrNull()?.let { "while the step ran: $it" }
        }
        harness.syncModules(disk.modules.map { it.module })
        gradle.install()
        perform("Opened", listOf(KatachiIntent.Opened), before = harness.state)
    }

    fun run(ops: List<Op>) = ops.forEach(::step)

    fun step(op: Op) {
        val before = harness.state
        val intents = when (op) {
            is Op.Redefine -> {
                disk = catalog.worlds[op.world % catalog.worlds.size]
                emptyList()
            }
            Op.Sync -> {
                harness.syncModules(disk.modules.map { it.module })
                listOf(KatachiIntent.SyncCompleted)
            }
            Op.DefinitionChanged -> listOf(KatachiIntent.DefinitionChanged)
            is Op.Reveal -> listOf(KatachiIntent.RevealTemplate(revealTargetOf(op.pick, before, harness.arch)))
            is Op.NextLoad -> emptyList<KatachiIntent>().also { gradle.nextLoad = op.outcome }
            is Op.NextRun -> emptyList<KatachiIntent>().also { gradle.nextRun = op.outcome }
            is Op.ConflictAnswer -> emptyList<KatachiIntent>().also {
                gradle.conflictChoice = op.choice
                gradle.conflictWaits = op.waits
            }
            Op.HoldCandidateReads -> emptyList<KatachiIntent>().also { candidates.holdReads() }
            Op.Release -> emptyList<KatachiIntent>().also {
                gradle.releaseGates()
                candidates.releaseReads()
            }
            is Op.DiskChanged -> emptyList<KatachiIntent>().also {
                candidates.change(op, before)
                harness.vm.onFilesChanged()
            }
            else -> intentsOf(op, ui(before)).also {
                if (op is Op.PickCandidate && it.isNotEmpty()) reached.merge("candidate picked", 1, Int::plus)
                if (op is Op.TypeCapture && it.isNotEmpty()) reached.merge("capture typed", 1, Int::plus)
            }
        }
        perform(op.toString(), intents, before)
    }

    private fun perform(label: String, intents: List<KatachiIntent>, before: KatachiScreenState) {
        trace += if (intents.isEmpty()) label else "$label -> ${intents.joinToString()}"
        gradle.beforeIntents(before, intents)
        intents.forEach(harness.vm::dispatch)
        dispatcher.runAll()
        val after = harness.state
        reached.countReached(intents, after)
        if (intents.any { it is KatachiIntent.RevealTemplate }) {
            if (before.searchQuery.isNotBlank() && after.searchQuery.isBlank()) reached.merge("[View template] cleared the search", 1, Int::plus)
            if ((before.view.collapsedModules - after.view.collapsedModules).isNotEmpty()) reached.merge("[View template] unfolded a module", 1, Int::plus)
        }
        val found = buildList {
            escaped.forEach { add("an exception escaped a coroutine: $it") }
            addAll(gradle.runViolations)
            midStep?.let { add(it) }
            addAll(stateViolationsOf(after))
            addAll(keptViolationsOf(before, intents, after))
            typedViolationOf(before, intents, after)?.let { add(it) }
            addAll(removedSetViolationsOf(before, intents, after))
            addAll(gradle.generationPlanViolationsOf(after))
        }
        val ui = try {
            ui(after)
        } catch (e: Exception) {
            fail("uiStateOf threw $e", after, null)
        }
        setReachedOf(after, ui).forEach { reached.merge(it, 1, Int::plus) }
        val problems = found + uiViolationsOf(after, ui) + setRowViolationsOf(after, ui) + revealViolationsOf(after, intents, ui) +
            // Held reads leave the candidates behind what is typed and on disk on purpose; once released they must catch up.
            (if (candidates.holdingReads) emptyList() else candidateViolationsOf(after, ui, candidates.disk)) + focusViolationsOf(before, intents, after)
        reached.countCandidatesReached(after, ui, intents)
        if (problems.isNotEmpty()) fail(problems.joinToString("\n  "), after, ui)
        if (render && ui != lastDrawn) {
            for (size in DockSize.entries) {
                try {
                    renderToolWindow(ui, size).close()
                    renders++
                } catch (e: Throwable) {
                    fail("drawing at ${size.name} (${size.width}x${size.height}) threw $e", after, null)
                }
            }
            lastDrawn = ui
        }
    }

    /** Typing into a field of an editable form reaches the state as typed. */
    private fun typedViolationOf(before: KatachiScreenState, intents: List<KatachiIntent>, after: KatachiScreenState): String? {
        if (before.generation != null) return null
        val input = intents.singleOrNull() as? KatachiIntent.Input ?: return null
        val now = after.form.inputOf(input.field)
        return if (now == input.value) null else "typed \"${input.value}\" into ${input.field.parameterName}, the state holds \"$now\""
    }

    private fun ui(state: KatachiScreenState): KatachiUiState = uiStateOf(state, language.strings, ScenarioHarness.NOW)

    private fun fail(problem: String, state: KatachiScreenState, ui: KatachiUiState?): Nothing {
        val picture = ui?.let { savePicture(it) }
        throw AssertionError(
            buildString {
                appendLine(problem)
                appendLine("in $language, after these steps:")
                trace.forEachIndexed { index, step -> appendLine("  ${index + 1}. $step") }
                appendLine("state: phase=${state.phase} loading=${state.loading} generation=${state.generation}")
                appendLine("form: selected=${state.form.selected.map { it.template }} inputs=${state.form.inputs.mapKeys { it.key.template }}")
                picture?.let { appendLine("screen: $it") }
            },
        )
    }

    private fun savePicture(ui: KatachiUiState): String? = try {
        val dir = File(System.getProperty("katachi.pbt.outDir") ?: "build/uiTest-failures")
        val file = File(dir, "failure-${System.nanoTime()}.png")
        renderToolWindow(ui, DockSize.Narrow).writePng(file)
        file.path
    } catch (_: Throwable) {
        null
    }

    override fun close() {
        gradle.releaseGates()
        candidates.close()
        scope.cancel()
    }
}

package me.tbsten.katachi.intellij.uitest.dialog

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import me.tbsten.katachi.intellij.data.generate.SingleFileGenerationRequest
import me.tbsten.katachi.intellij.data.generate.TargetState
import me.tbsten.katachi.intellij.data.placement.TemplatePlacementIndex
import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.uitest.pbt.FakeDisk
import me.tbsten.katachi.intellij.presentation.dialog.CaptureSeedPort
import me.tbsten.katachi.intellij.presentation.dialog.GenerateDialogIntent
import me.tbsten.katachi.intellij.presentation.dialog.GenerateDialogState
import me.tbsten.katachi.intellij.presentation.dialog.GenerateDialogViewModel
import me.tbsten.katachi.intellij.presentation.entry.EntryOrigin
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.snapshotOf
import me.tbsten.katachi.intellij.uitest.pbt.DialogOp
import me.tbsten.katachi.intellij.uitest.pbt.DialogScenario
import me.tbsten.katachi.intellij.uitest.pbt.DiskKind
import java.nio.file.Path

/**
 * The real [GenerateDialogViewModel] played through [DialogOp]s on one thread: its scope and the
 * existing-file check each run on a [ManualDispatcher] that the machine drains after every step, so a
 * sequence always plays the same way and kotest can shrink it. The seeds come from the real
 * [TemplatePlacementIndex] built from the same list, the New menu's tree from the real tree, and the
 * pre-check is a fake over [disk] that records every call.
 *
 * After each step the state is checked by [stateProblemsOf], the step by [transitionProblemsOf], and
 * [Generate] by [generationProblemsOf]; the opening is checked against the file or the leaf it came from ([DialogOpening]).
 *
 * ```kotlin
 * DialogMachine(scenario).use { it.run() }
 * ```
 */
internal class DialogMachine(
    private val scenario: DialogScenario,
    /** Called with the step's name and the view once the step's checks passed (the opening is step `opened`): D3b draws here. */
    private val onSettled: (step: String, view: DialogView) -> Unit = { _, _ -> },
) : AutoCloseable {
    private val edt = ManualDispatcher()
    private val background = ManualDispatcher()
    private val escaped = mutableListOf<Throwable>()
    private val dialogScope = CoroutineScope(edt + SupervisorJob() + CoroutineExceptionHandler { _, e -> escaped += e })
    private val definitions = scenario.world.definitions

    /** Per definition, the indexes of its pool that the shared list holds now, in list order. */
    private val visible: MutableList<List<Int>> = definitions.map { it.pool.indices.toList() }.toMutableList()
    private var index: TemplatePlacementIndex = indexOfVisible()
    private val disk = mutableMapOf<Path, DiskKind>()

    /** The directories the capture candidates are read from. */
    private val candidateDisk = FakeDisk()
    private val checks = mutableListOf<Path?>()
    private val trace = mutableListOf<String>()
    private var cancelled = false
    private var checksAtCancel = 0
    private var lastShown: LastShown? = null

    /** What the steps reached, for the coverage report. */
    val reached: MutableMap<String, Int> = sortedMapOf()

    private val origin: EntryOrigin
    private val viewModel: GenerateDialogViewModel

    init {
        val opening = DialogOpening(scenario.origin, definitions, index, ::listedRows)
        val request = opening.request()
        origin = request.origin
        viewModel = GenerateDialogViewModel(
            scope = dialogScope,
            request = request,
            candidates = listedRows(),
            seeds = CaptureSeedPort { from, template -> index.seedsFor(from, template) },
            checkTarget = { target ->
                checks += target
                target?.let { answerOf(disk[it] ?: DiskKind.Missing) } ?: TargetState.Absent
            },
            rootOf = { it.linkedRootPath },
            checkContext = background,
            settle = {},
            candidateLister = candidateDisk.lister,
        )
        drain()
        opening.problemsOf(request, viewModel.state.value, origin).takeIf { it.isNotEmpty() }?.let { fail("opening", it) }
        verify("opened", null, null)
    }

    private fun indexOfVisible(): TemplatePlacementIndex = TemplatePlacementIndex.build(
        definitions.mapIndexed { d, def -> snapshotOf(def.module, visible[d].map { def.pool[it] }) },
    ) { it.linkedRootPath }

    private fun listedRows(): List<ModuleTemplate> = definitions.flatMapIndexed { d, def -> visible[d].map { ModuleTemplate(def.module, def.pool[it]) } }

    private fun view(state: GenerateDialogState = viewModel.state.value) = DialogView(state, listedRows(), index, origin, disk.toMap(), cancelled, candidateDisk)

    private fun drain() {
        while (edt.pending + background.pending > 0) {
            edt.runAll()
            background.runAll()
        }
    }

    fun run() = scenario.ops.forEach(::step)

    fun step(op: DialogOp) {
        val before = view()
        val b = before.state
        var typed: Pair<String, String>? = null
        var request: Pair<SingleFileGenerationRequest?, SingleFileGenerationRequest?>? = null
        trace += op.toString()
        count("op ${op::class.simpleName}")
        when (op) {
            is DialogOp.SelectTemplate -> b.candidates.takeIf { it.isNotEmpty() }?.let { viewModel.dispatch(GenerateDialogIntent.SelectTemplate(it[op.pick % it.size].id)) }
            is DialogOp.SelectDefinition -> b.definitions.takeIf { it.isNotEmpty() }?.let { viewModel.dispatch(GenerateDialogIntent.SelectDefinition(it[op.pick % it.size].id)) }
            is DialogOp.Type -> typed = input(b, op.field, op.text)
            is DialogOp.Clear -> typed = input(b, op.field, "")
            is DialogOp.PickCandidate -> typed = candidatePickOf(b, op)?.let { (field, value) ->
                count("candidate picked")
                input(b, field, value)
            }
            is DialogOp.DiskChanged -> candidateDisk.changeUnderCapture(op, b)?.let { reachedKey ->
                count(reachedKey)
                viewModel.dispatch(GenerateDialogIntent.FilesChangedOutside)
            }
            is DialogOp.Shrink -> changeList { d -> visible[d] = definitions[d].pool.indices.filter { Math.floorMod(op.salt * 31 + it * 17 + d * 5 + op.salt / 7, 3) != 0 } }
            DialogOp.Restore -> changeList { d -> visible[d] = definitions[d].pool.indices.toList() }
            is DialogOp.Rotate -> changeList { d -> visible[d] = visible[d].let { list -> if (list.isEmpty()) list else list.drop(op.by % list.size) + list.take(op.by % list.size) } }
            is DialogOp.ExternalWrite -> b.target?.let { target ->
                if (op.kind == DiskKind.Missing) disk.remove(target) else disk[target] = op.kind
                viewModel.dispatch(GenerateDialogIntent.FilesChangedOutside)
            }
            is DialogOp.Cancel -> cancel(op.mode, b)
            DialogOp.Generate -> request = viewModel.generationRequest() to viewModel.generationRequest()
        }
        drain()
        val after = view()
        val problems = mutableListOf<String>()
        if (escaped.isNotEmpty()) problems += "an exception escaped the dialog's scope: ${escaped.first()}"
        if (cancelled && checks.size != checksAtCancel) problems += "the target was checked after the dialog was cancelled"
        if (checks.any { it == null }) problems += "the pre-check was asked about no file"
        problems += transitionProblemsOf(op, before, after, lastShown, typed)
        if (request != null) {
            problems += generationProblemsOf(after, request.first, request.second)
            count(if (request.first == null) "generate refused" else "generate requested")
        }
        verify(op.toString(), problems, after)
    }

    private fun input(state: GenerateDialogState, field: Int, text: String): Pair<String, String>? {
        val target = state.fields.takeIf { it.isNotEmpty() }?.get(field % state.fields.size) ?: return null
        viewModel.dispatch(GenerateDialogIntent.Input(target.name, text))
        return target.name to text
    }

    private fun changeList(update: (Int) -> Unit) {
        definitions.indices.forEach(update)
        index = indexOfVisible()
        viewModel.dispatch(GenerateDialogIntent.ListChanged(listedRows()))
    }

    /** [mode] 0: at rest; 1: an input is queued; 2: the input reached the ViewModel and its check is queued in the background. */
    private fun cancel(mode: Int, state: GenerateDialogState) {
        checksAtCancel = checks.size
        if (mode >= 1) state.fields.firstOrNull()?.let { viewModel.dispatch(GenerateDialogIntent.Input(it.name, "Cancelled${mode}")) }
        if (mode == 2) edt.runAll()
        dialogScope.cancel()
        cancelled = true
    }

    private fun verify(step: String, extra: List<String>?, after: DialogView?) {
        val current = after ?: view()
        val problems = (extra ?: emptyList()) + stateProblemsOf(current) + candidateProblemsOf(current)
        current.selected?.let { lastShown = LastShown(it, current.values) }
        if (problems.isNotEmpty()) fail(step, problems)
        reached.countDialogReached(current, cancelled)
        onSettled(step, current)
    }

    private fun fail(step: String, problems: List<String>): Nothing {
        val s = viewModel.state.value
        throw AssertionError(
            buildString {
                appendLine("after $step:")
                problems.forEach { appendLine("  - $it") }
                appendLine("state: selected=${s.selectedTemplate.template} fields=${s.fields.map { "${it.name}=${it.value}" }} path='${s.targetPath}' notice=${s.targetNotice} canGenerate=${s.canGenerate} listNotice=${s.listNotice}")
                appendLine("origin: ${scenario.origin} -> $origin")
                appendLine("steps: ${trace.joinToString(" ; ")}")
            },
        )
    }

    private fun count(key: String) = reached.merge(key, 1, Int::plus)

    override fun close() {
        dialogScope.cancel()
    }
}

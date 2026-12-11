package me.tbsten.katachi.intellij.presentation

import com.intellij.openapi.diagnostic.logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tbsten.katachi.intellij.data.ProjectFileSystem
import me.tbsten.katachi.intellij.data.generate.GenerationListener
import me.tbsten.katachi.intellij.data.generate.GenerationSession
import me.tbsten.katachi.intellij.data.generate.filesToOpen
import me.tbsten.katachi.intellij.data.gradle.GradleTaskRunner
import me.tbsten.katachi.intellij.model.ConflictQuestion
import me.tbsten.katachi.intellij.model.GenerationFailure
import me.tbsten.katachi.intellij.model.GenerationItemResult
import me.tbsten.katachi.intellij.model.GenerationReport
import me.tbsten.katachi.intellij.model.GradleFailure
import me.tbsten.katachi.intellij.model.TemplateId
import java.nio.file.Path

// Runs the generation the tool window's Generate button starts, after the load running now (if any) has ended.
internal class GenerationController(
    private val scope: CoroutineScope,
    private val runner: GradleTaskRunner,
    private val fileSystem: ProjectFileSystem,
    private val effects: IdeEffects,
    private val state: MutableStateFlow<KatachiScreenState>,
    private val loads: TemplateListLoader,
) {
    // Written on the EDT or in the background, read on the other.
    @Volatile private var job: Job? = null

    @Volatile private var session: GenerationSession? = null

    @Volatile private var label: String? = null

    /** The files the running or last generation writes. */
    @Volatile var ownWrites: Set<Path> = emptySet()
        private set

    fun generate() {
        val current = state.value
        if (current.generation != null) return
        // A background refresh over a cache does not block (E-41): generation waits for it instead.
        if (current.generateBlocker != null) return
        val refreshing = loads.isRunning
        label = null
        state.update { if (it.generation == null) startGeneration(it, waitingForLoad = refreshing) else it }
        // This job's own session: its cleanup must not clear the session of a generation started
        // after this one was cancelled (Generate pressed again right after cancelling).
        val session = newSession()
        job = scope.launch {
            try {
                loads.await()
                val screen = state.value
                if (generateBlockerOf(screen.rows, screen.form, BusyState.Idle) != null) {
                    // The refreshed list no longer allows it (a template or a parameter changed).
                    state.update { it.copy(generation = null) }
                    return@launch
                }
                run(screen, session)
            } catch (e: CancellationException) {
                // cancel() already left the running state, or the project is closing.
                throw e
            } catch (e: Exception) {
                LOG.warn("Generating from katachi templates failed unexpectedly", e)
                val failure = GenerationFailure.NotReached(GradleFailure.Other(listOf(messageOf(e))))
                state.update { abortGeneration(it, failure, label) }
            } finally {
                if (this@GenerationController.session === session) this@GenerationController.session = null
            }
        }
    }

    fun cancel() {
        if (state.value.generation !is GenerationState.Running) return
        val active = session
        if (active != null) {
            active.cancel()
        } else {
            // Waiting for a load, or not at the session yet: nothing has run, so back to the form.
            job?.cancel()
            state.update { it.copy(generation = null) }
        }
    }

    /** Leaves the result screen for the form [next] makes of it. */
    fun finishResult(next: (KatachiScreenState, GenerationReport) -> FormState) {
        val finished = state.value.generation as? GenerationState.Finished ?: return
        state.update { leaveResult(it, next(it, finished.report)) }
    }

    private fun newSession(): GenerationSession = GenerationSession(runner, fileSystem) { question ->
        val ids = question.templateIds
        state.update { updateGenerationRow(it, ids, GenerationRowStatus.AwaitingConflict).withConflict(question) }
        try {
            effects.askConflict(question)
        } finally {
            state.update { updateGenerationRow(it, ids, GenerationRowStatus.Running(null)).withConflict(null) }
        }
    }

    private suspend fun run(screen: KatachiScreenState, session: GenerationSession) {
        val rows = screen.rows.filter { screen.form.isSelected(it.id) }
        val items = generationItemsOf(rows, screen.form)
        ownWrites = items.flatMap { it.expectedPaths }.toSet()
        // From here on "cancel" reaches the session, also while saving and labelling (E-21).
        this.session = session
        effects.saveAllDocuments()
        val label = effects.putLocalHistoryLabel(rows.map { it.template.title })
        this.label = label
        if (session.isCancelRequested) {
            // Cancelled before any build ran: back to the form, as if Generate had not been pressed.
            state.update { it.copy(generation = null) }
            return
        }
        val listener = object : GenerationListener {
            private var current: List<TemplateId> = emptyList()

            override fun onItemStarted(index: Int) {
                val ids = items[index].templateIds
                current = ids
                state.update { updateGenerationRow(it, ids, GenerationRowStatus.Running(null)) }
            }

            override fun onTask(taskPath: String) {
                if (current.isEmpty()) return
                state.update { updateGenerationRow(it, current, GenerationRowStatus.Running(taskPath)) }
            }

            override fun onItemFinished(index: Int, result: GenerationItemResult) {
                state.update { updateGenerationRow(it, items[index].templateIds, GenerationRowStatus.Finished(result)) }
            }
        }
        val report = session.run(items, screen.form.onExisting, listener)
        ownWrites = ownWrites + report.writtenFiles.map { it.path }
        var opened = emptyList<Path>()
        try {
            effects.refreshFiles(report.writtenFiles.map { it.path })
            val toOpen = filesToOpen(report, effects.openAfterGeneration())
            if (toOpen.isNotEmpty()) opened = effects.openFiles(toOpen)
        } finally {
            // The files are written whatever the IDE did with them: the result shows either way.
            state.update { it.copy(generation = GenerationState.Finished(report, label, opened)) }
        }
        effects.notifyGenerationFinished(report)
    }

    private companion object {
        val LOG = logger<GenerationController>()
    }
}

private fun KatachiScreenState.withConflict(question: ConflictQuestion?): KatachiScreenState {
    val running = generation as? GenerationState.Running ?: return this
    return copy(generation = running.copy(conflict = question))
}

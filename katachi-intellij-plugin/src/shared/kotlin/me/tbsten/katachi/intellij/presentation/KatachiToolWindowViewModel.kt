package me.tbsten.katachi.intellij.presentation

import com.intellij.openapi.diagnostic.logger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import me.tbsten.katachi.intellij.data.ProjectFileSystem
import me.tbsten.katachi.intellij.data.detect.SyncedProjectSource
import me.tbsten.katachi.intellij.data.gradle.GradleTaskRunner
import me.tbsten.katachi.intellij.data.gradle.SerialGradleTaskRunner
import me.tbsten.katachi.intellij.data.placement.DirectoryLister
import me.tbsten.katachi.intellij.data.placement.placementRootOf
import me.tbsten.katachi.intellij.data.load.LoadResult
import me.tbsten.katachi.intellij.data.load.DefinitionLoader
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.ModuleId
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

// dispatch is called on the EDT; work runs in the background, so every state change goes through `update`.
// Gradle runs one build at a time: a runner that is not a SerialGradleTaskRunner is wrapped in one.
// Loading the template list is TemplateListLoader's, generating is GenerationController's; this class keeps the form and the capture candidates.
internal class KatachiToolWindowViewModel(
    private val scope: CoroutineScope,
    syncedProject: SyncedProjectSource,
    runner: GradleTaskRunner,
    private val fileSystem: ProjectFileSystem,
    effects: IdeEffects,
    initial: KatachiScreenState = KatachiScreenState(),
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    loadsWithoutUser: () -> Boolean = { true },
    candidateLister: DirectoryLister = DirectoryLister { emptyList() },
    candidateSettle: suspend () -> Unit = { delay(CaptureCandidateLoader.SETTLE_MILLIS) },
) {
    private val mutableState = MutableStateFlow(initial)
    val state: StateFlow<KatachiScreenState> = mutableState.asStateFlow()

    private val runner: GradleTaskRunner = runner as? SerialGradleTaskRunner ?: SerialGradleTaskRunner(runner)

    private val loads = TemplateListLoader(
        scope = scope,
        syncedProject = syncedProject,
        loader = DefinitionLoader(this.runner, fileSystem),
        effects = effects,
        state = mutableState,
        ioDispatcher = ioDispatcher,
        loadsWithoutUser = loadsWithoutUser,
        onDefinitionRead = { force ->
            candidateRoots.clear()
            syncCandidates(force)
        },
    )

    private val generation = GenerationController(scope, this.runner, fileSystem, effects, mutableState, loads)

    private val entryOwnWrites: MutableSet<Path> = ConcurrentHashMap.newKeySet()

    val loadStarted: StateFlow<Boolean> = loads.loadStarted

    val isLoadRunning: Boolean get() = loads.isRunning

    val isGenerating: Boolean get() = mutableState.value.generation is GenerationState.Running

    /** Returns once the detection or load running now (if any) has ended. */
    suspend fun awaitLoad() {
        loads.await()
    }

    private val candidateLoader = CaptureCandidateLoader(
        scope = scope,
        lister = candidateLister,
        ioContext = ioDispatcher,
        settle = candidateSettle,
        onFailure = { LOG.warn("Reading the directories for the capture candidates failed", it) },
        onLoaded = { field, list ->
            mutableState.update { state ->
                val next = if (list == null) state.captureCandidates - field else state.captureCandidates + (field to list)
                if (next == state.captureCandidates) state else state.copy(captureCandidates = next)
            }
        },
    )

    private val requestedFields = HashSet<FieldId>()

    private val candidateRoots = ConcurrentHashMap<ModuleId, Path>()

    private val ideIntents = IdeIntentHandler(scope, this.runner, fileSystem, effects, { mutableState.value }, { mutableState.update(it) })

    val definitionModules: List<KatachiModule> get() = mutableState.value.modules

    fun isOwnWrite(path: Path): Boolean = path in generation.ownWrites || path in entryOwnWrites

    fun registerOwnWrite(path: Path) {
        entryOwnWrites.add(path)
    }

    fun dispatch(intent: KatachiIntent) {
        dispatchIntent(intent)
        syncCandidates()
    }

    fun onFilesChanged() {
        candidateRoots.clear()
        syncCandidates(force = true)
    }

    // Returns false while a detection, a load or a generation is still going; the automatic reload waits for it and asks again. On the EDT.
    fun reloadIfIdle(): Boolean = loads.reloadIfIdle()

    suspend fun reloadForGeneration(module: KatachiModule): LoadResult = loads.reloadForGeneration(module)

    private fun syncCandidates(force: Boolean = false) {
        // Called from the EDT (dispatch), the background (a load or a generation ended) and the VFS listener. The state is
        // read inside the lock, so a caller that got the lock later always works from a newer state than the one before it.
        synchronized(candidateLoader.lock) {
            val state = mutableState.value
            val wanted = state.rows
                .filter { state.form.isSelected(it.id) && it.id in state.form.expanded && it.template.unavailability == null }
                .flatMap { row -> candidateRequestsOf(row, state.form.inputsOf(row.id), candidateRoots.getOrPut(row.module.id) { placementRootOf(row.module, fileSystem) }) }
            val wantedFields = wanted.map { it.field }.toSet()
            for (field in requestedFields - wantedFields) candidateLoader.forget(field)
            requestedFields.clear()
            requestedFields.addAll(wantedFields)
            for (request in wanted) candidateLoader.request(request, force)
            if (state.captureCandidates.keys.any { it !in wantedFields }) {
                mutableState.update { current -> current.copy(captureCandidates = current.captureCandidates.filterKeys { it in wantedFields }) }
            }
        }
    }

    private fun dispatchIntent(intent: KatachiIntent) {
        var applied = false
        // update, not read-then-write: a load or a generation may be updating the state meanwhile.
        mutableState.update { current ->
            val next = applyFormIntent(current, intent)
            applied = next != null
            next ?: current
        }
        if (applied) return
        if (ideIntents.handle(intent)) return
        when (intent) {
            KatachiIntent.Opened -> loads.onOpened()
            KatachiIntent.EnsureLoaded -> loads.ensureLoaded()
            KatachiIntent.SyncCompleted -> loads.onSyncCompleted()
            KatachiIntent.Reload -> loads.reloadIfIdle()
            KatachiIntent.CancelLoad -> loads.cancel()
            KatachiIntent.Generate -> generation.generate()
            KatachiIntent.CancelGeneration -> generation.cancel()
            KatachiIntent.RetryRemaining -> generation.finishResult { state, report -> retryRemaining(state.form, report) }
            KatachiIntent.ContinueGenerating -> generation.finishResult { state, _ -> continueGenerating(state.form, state.rows) }
            KatachiIntent.UncheckAll -> generation.finishResult { state, _ -> uncheckAll(state.form) }
            else -> Unit
        }
    }

    private companion object {
        val LOG = logger<KatachiToolWindowViewModel>()
    }
}

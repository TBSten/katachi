package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import me.tbsten.katachi.intellij.data.detect.SyncedProjectSource
import me.tbsten.katachi.intellij.data.detect.detectDefinitionModules
import me.tbsten.katachi.intellij.data.gradle.GradleRunListener
import me.tbsten.katachi.intellij.data.load.DefinitionLoader
import me.tbsten.katachi.intellij.data.load.LoadResult
import me.tbsten.katachi.intellij.model.DetectionResult
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.ModuleId

// One detection or load of the template list, and what it does to the tool window's state. TemplateListLoader decides when.
// The synced data and cached JSON are read on ioDispatcher.
internal class TemplateListReads(
    private val syncedProject: SyncedProjectSource,
    private val loader: DefinitionLoader,
    private val effects: IdeEffects,
    private val state: MutableStateFlow<KatachiScreenState>,
    private val ioDispatcher: CoroutineDispatcher,
) {
    // Written on the EDT or in the background, read on the other.
    @Volatile private var detection: DetectionResult? = null

    /** Detects the definition modules; false when there is nothing to load (none, or [onlyWhenModulesChanged] and the same ones). */
    suspend fun detect(onlyWhenModulesChanged: Boolean = false): Boolean {
        state.update { it.copy(phase = if (it.snapshots.isEmpty()) ScreenPhase.Initializing else it.phase) }
        // Walking the synced data and parsing the cached JSON are too slow for the EDT (a large Android build).
        val (detected, cached) = withContext(ioDispatcher) {
            val found = detectDefinitionModules(syncedProject.read())
            found to if (found is DetectionResult.Found) loader.readCached(found.modules, found.katachiVersions) else emptyList()
        }
        val result = withKnownCapabilities(detected, state.value.modules)
        val modules = when (result) {
            is DetectionResult.Found -> result.modules
            is DetectionResult.TaskListMissing -> result.candidates
            else -> null
        }
        val unchanged = modules == state.value.modules && state.value.snapshots.isNotEmpty()
        if (onlyWhenModulesChanged && unchanged) return false
        detection = result
        if (modules == null) {
            // No list to show a result on: it goes, as when a load leaves no template (applyLoaded).
            state.update {
                it.copy(phase = ScreenPhase.Empty(emptyReasonOf(result)), modules = emptyList(), generation = it.generation as? GenerationState.Running)
            }
            return false
        }
        // The list on screen is newer than the cache when the modules did not change.
        if (!unchanged) {
            state.update { state ->
                val snapshots = provisionalSnapshotsOf(modules, state.snapshots, cached)
                if (snapshots.isEmpty()) state.copy(modules = modules) else applyLoaded(state.copy(modules = modules), snapshots)
            }
        }
        return true
    }

    /** Loads the templates of the detected modules into the state. */
    suspend fun load(): LoadResult {
        state.update { it.copy(loading = LoadingState(isInitial = it.snapshots.isEmpty())) }
        val listener = object : GradleRunListener {
            override fun onTask(taskPath: String) {
                state.update { it.copy(loading = it.loading?.copy(currentTask = taskPath)) }
            }
        }
        effects.saveAllDocuments()
        val modules = state.value.modules
        val found = detection
        val result = when (found) {
            is DetectionResult.TaskListMissing -> loader.loadCandidates(found.candidates, versions(), listener)
            else -> loader.load(modules, versions(), listener)
        }
        // A candidate that answered a task has it: the next load runs that task only, and 0.2.x is told from 0.3.
        val answered = if (found is DetectionResult.TaskListMissing && result is LoadResult.Loaded) result.snapshots.associate { it.module.id to it.module } else emptyMap()
        if (found is DetectionResult.TaskListMissing && answered.isNotEmpty()) {
            detection = DetectionResult.TaskListMissing(found.candidates.map { answered[it.id] ?: it })
        }
        state.update { state ->
            when (result) {
                is LoadResult.Loaded -> applyLoaded(state.copy(modules = state.modules.map { answered[it.id] ?: it }), result.snapshots)
                is LoadResult.Failed -> applyLoadFailed(state, result.failure, result.output)
            }
        }
        if (result is LoadResult.Failed) effects.notifyLoadFailed()
        return result
    }

    /** Loads [module] alone and puts its templates in the state next to the other modules'. */
    suspend fun loadOne(module: KatachiModule): LoadResult {
        val result = loader.load(listOf(module), versions(), object : GradleRunListener {})
        if (result is LoadResult.Loaded) {
            state.update { state ->
                val others = state.snapshots.filter { snapshot -> result.snapshots.none { it.module.id == snapshot.module.id } }
                val modules = if (state.modules.any { it.id == module.id }) state.modules else state.modules + module
                applyLoaded(state.copy(modules = modules), (others + result.snapshots).sortedBy { snapshot -> modules.indexOfFirst { it.id == snapshot.module.id } })
            }
        }
        return result
    }

    private fun versions(): Map<ModuleId, String> = (detection as? DetectionResult.Found)?.katachiVersions.orEmpty()
}

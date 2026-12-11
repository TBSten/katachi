package me.tbsten.katachi.intellij.presentation

import com.intellij.openapi.diagnostic.logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tbsten.katachi.intellij.data.detect.SyncedProjectSource
import me.tbsten.katachi.intellij.data.load.DefinitionLoader
import me.tbsten.katachi.intellij.data.load.LoadResult
import me.tbsten.katachi.intellij.model.GradleFailure
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.LoadFailure

// Decides when the definition modules are detected and their templates loaded (TemplateListReads), one detection or load at a time.
// onDefinitionRead runs after the definition was read again.
internal class TemplateListLoader(
    private val scope: CoroutineScope,
    private val syncedProject: SyncedProjectSource,
    private val loader: DefinitionLoader,
    private val effects: IdeEffects,
    private val state: MutableStateFlow<KatachiScreenState>,
    private val ioDispatcher: CoroutineDispatcher,
    private val loadsWithoutUser: () -> Boolean,
    private val onDefinitionRead: (force: Boolean) -> Unit,
) {
    private val reads = TemplateListReads(syncedProject, loader, effects, state, ioDispatcher)

    // Written on the EDT or in the background, read on the other.
    @Volatile private var job: Job? = null

    private var opened = false

    private var detectedForEntries = false

    private val mutableLoadStarted = MutableStateFlow(false)

    val loadStarted: StateFlow<Boolean> = mutableLoadStarted.asStateFlow()

    val isRunning: Boolean get() = job?.isActive == true

    /** Returns once the detection or load running now (if any) has ended. */
    suspend fun await() {
        job?.join()
    }

    fun cancel() {
        job?.cancel()
    }

    fun onOpened() {
        if (opened) return
        opened = true
        // An entry may have loaded the list already: the tool window shows it as it is (issue 11).
        startLoad()
    }

    // Only after a load: a sync alone never runs Gradle for someone who does not look (spec 04, decision 16).
    fun onSyncCompleted() {
        when {
            mutableLoadStarted.value -> if (state.value.phase !is ScreenPhase.Ready) detectAndLoad() else redetectAfterSync()
            detectedForEntries -> detectOnly()
        }
    }

    // Returns false while a detection, a load or a generation is still going; the automatic reload waits for it and asks again. On the EDT.
    fun reloadIfIdle(): Boolean {
        if (state.value.generation is GenerationState.Running || isRunning) return false
        mutableLoadStarted.value = true
        launchLoad(detect = true)
        return true
    }

    fun ensureLoaded() {
        if (mutableLoadStarted.value) return
        if (loadsWithoutUser()) {
            startLoad()
        } else if (!detectedForEntries) {
            detectedForEntries = true
            detectOnly()
        }
    }

    suspend fun reloadForGeneration(module: KatachiModule): LoadResult {
        job?.join()
        mutableLoadStarted.value = true
        effects.saveAllDocuments()
        val result = reads.loadOne(module)
        if (result is LoadResult.Loaded) onDefinitionRead(true)
        return result
    }

    private fun startLoad() {
        if (mutableLoadStarted.value) return
        mutableLoadStarted.value = true
        launchLoad(detect = true, after = job)
    }

    private fun detectOnly() {
        if (isRunning) return
        job = scope.launch {
            try {
                reads.detect()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LOG.warn("Reading the katachi definition modules failed unexpectedly", e)
            }
        }
    }

    private fun redetectAfterSync() {
        if (state.value.generation is GenerationState.Running || isRunning) return
        launchLoad(detect = true, onlyWhenModulesChanged = true)
    }

    private fun detectAndLoad() {
        if (isRunning) return
        launchLoad(detect = true)
    }

    private fun launchLoad(detect: Boolean, onlyWhenModulesChanged: Boolean = false, after: Job? = null) {
        job = scope.launch {
            try {
                after?.join()
                if (detect && !reads.detect(onlyWhenModulesChanged)) return@launch
                val result = reads.load()
                // The definition was read again: what the candidates were read from may have changed with it.
                onDefinitionRead(result is LoadResult.Loaded)
            } catch (e: CancellationException) {
                state.update(::applyLoadCancelled)
                throw e
            } catch (e: Exception) {
                LOG.warn("Loading the katachi templates failed unexpectedly", e)
                state.update { applyLoadFailed(it, LoadFailure.Gradle(GradleFailure.Other(listOf(messageOf(e)))), emptyList()) }
            }
        }
    }

    private companion object {
        val LOG = logger<TemplateListLoader>()
    }
}

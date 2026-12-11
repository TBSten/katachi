package me.tbsten.katachi.intellij.ide

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.tbsten.katachi.intellij.data.placement.PlacementIndexState
import me.tbsten.katachi.intellij.data.placement.TemplatePlacementIndex
import me.tbsten.katachi.intellij.model.DescriptionSnapshot
import me.tbsten.katachi.intellij.presentation.KatachiToolWindowViewModel
import me.tbsten.katachi.intellij.presentation.PlacementIndexSource
import me.tbsten.katachi.intellij.presentation.placementIndexStateOf

// Keeps the placement index of the templates the tool window loaded, and updates the editor notifications when it changes.
@OptIn(ExperimentalCoroutinesApi::class) // mapLatest: a newer list cancels the index still being built.
internal class PlacementIndexPublisher(
    private val buildIndex: (List<DescriptionSnapshot>) -> TemplatePlacementIndex,
    private val refreshNotifications: () -> Unit,
) {
    private val mutableState = MutableStateFlow<PlacementIndexState>(PlacementIndexState.NotLoaded)

    val state: StateFlow<PlacementIndexState> = mutableState.asStateFlow()

    private var lastIndex: Pair<List<DescriptionSnapshot>, TemplatePlacementIndex>? = null
    private val indexLock = Any()

    /** Follows [viewModel]'s templates; off the EDT: the index walks every template (thread placement in plan chapter 1). */
    fun follow(scope: CoroutineScope, viewModel: KatachiToolWindowViewModel) {
        scope.launch {
            combine(viewModel.state, viewModel.loadStarted) { state, started -> PlacementIndexSource.of(state, started) }
                .distinctUntilChanged()
                .mapLatest { source -> placementIndexStateOf(source, ::indexOf) }
                .flowOn(Dispatchers.Default)
                .collect(::publish)
        }
    }

    /** Builds the index of [snapshots] and publishes it now, not when the collector gets to it: the caller resolves its target against it. */
    suspend fun publishNow(snapshots: List<DescriptionSnapshot>): TemplatePlacementIndex {
        val index = withContext(Dispatchers.Default) { indexOf(snapshots) }
        publish(PlacementIndexState.Ready(index))
        return index
    }

    private fun indexOf(snapshots: List<DescriptionSnapshot>): TemplatePlacementIndex = synchronized(indexLock) {
        lastIndex?.let { (from, index) -> if (from === snapshots) return index }
        buildIndex(snapshots).also { lastIndex = snapshots to it }
    }

    private fun publish(state: PlacementIndexState) {
        if (mutableState.value == state) return
        mutableState.value = state
        sdkCall("update the editor notifications") { refreshNotifications() }
    }
}

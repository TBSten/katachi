package me.tbsten.katachi.intellij.ide

import com.intellij.openapi.application.EDT
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.tbsten.katachi.intellij.data.load.LoadResult
import me.tbsten.katachi.intellij.model.DefinitionErrors
import me.tbsten.katachi.intellij.model.DefinitionState
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.LoadFailure

/** What [reloadAndAwait] left. */
internal sealed interface DefinitionReload {
    /** The tool window is generating; nothing was read. */
    data object Busy : DefinitionReload

    /** [failure] is set only for a one-module reload that failed: a reload of every module shows its failure in [state]. */
    data class Done(val state: DefinitionState, val errors: DefinitionErrors, val failure: LoadFailure?) : DefinitionReload
}

/**
 * Reads every definition module again ([module] alone when given) once the load running now has ended, and returns
 * what it left. [DefinitionReload.Busy] while anything generates: a reload then would change the templates under it.
 */
internal suspend fun KatachiProjectService.reloadAndAwait(module: KatachiModule? = null): DefinitionReload {
    viewModel.awaitLoad()
    var failure: LoadFailure? = null
    if (module != null) {
        if (isGenerationRunning) return DefinitionReload.Busy
        failure = (viewModel.reloadForGeneration(module) as? LoadResult.Failed)?.failure
    } else {
        // reloadIfIdle refuses while a load runs; one may start between the join and the hop to the EDT.
        while (true) {
            val started = withContext(Dispatchers.EDT) { if (isGenerationRunning) null else viewModel.reloadIfIdle() } ?: return DefinitionReload.Busy
            viewModel.awaitLoad()
            if (started) break
        }
    }
    return DefinitionReload.Done(settledDefinitions(), definitionErrors.value, failure)
}

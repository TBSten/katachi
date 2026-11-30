package me.tbsten.katachi.intellij.data.generate

import me.tbsten.katachi.intellij.data.placement.TemplatePlacementIndex
import me.tbsten.katachi.intellij.model.DescriptionSnapshot
import me.tbsten.katachi.intellij.model.GenerationFailure
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.LoadFailure
import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.presentation.entry.EntryOrigin
import java.nio.file.Path

internal data class SingleFileGenerationRequest(
    val template: ModuleTemplate,
    val origin: EntryOrigin,
    val args: List<Pair<String, String>>,
    val target: Path?,
)

internal enum class TargetState {
    Absent,

    Empty,

    OwnProvisional,

    HasContent,

    Undecided,
}

internal sealed interface EntryGenerationRefusal {
    data class TargetHasContent(val target: Path) : EntryGenerationRefusal

    data class ModuleMissing(val directory: Path) : EntryGenerationRefusal
}

internal sealed interface EntryGenerationFailure {
    data class CatalogReloadFailed(val failure: LoadFailure) : EntryGenerationFailure

    data object TemplateGone : EntryGenerationFailure

    data class TargetMoved(val newTarget: Path?) : EntryGenerationFailure

    data class ChangedMeanwhile(val target: Path) : EntryGenerationFailure

    data class Katachi(val failure: GenerationFailure) : EntryGenerationFailure

    data class Ide(val action: String) : EntryGenerationFailure
}

internal sealed interface SingleFileGenerationResult {
    data class Generated(val files: List<Path>) : SingleFileGenerationResult

    data class Refused(val refusal: EntryGenerationRefusal) : SingleFileGenerationResult

    data class Failed(val failure: EntryGenerationFailure) : SingleFileGenerationResult
}

internal sealed interface GenerationCatalogReload {
    data class Reloaded(val snapshots: List<DescriptionSnapshot>, val index: TemplatePlacementIndex) : GenerationCatalogReload

    data class Failed(val failure: LoadFailure) : GenerationCatalogReload
}

internal interface GenerationCatalogPort {
    suspend fun reloadForGeneration(module: KatachiModule): GenerationCatalogReload

    fun registerOwnWrite(path: Path)
}

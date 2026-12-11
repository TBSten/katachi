package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.model.DescriptionSnapshot
import me.tbsten.katachi.intellij.model.DetectionResult
import me.tbsten.katachi.intellij.model.KatachiModule

// The cache may hold the answer of a load that was stopped, which the screen never took: showing it for a module on screen would drop checks (E-45).
internal fun provisionalSnapshotsOf(
    modules: List<KatachiModule>,
    shown: List<DescriptionSnapshot>,
    cached: List<DescriptionSnapshot>,
): List<DescriptionSnapshot> = modules.mapNotNull { module ->
    shown.firstOrNull { it.module.id == module.id }?.copy(module = module) ?: cached.firstOrNull { it.module.id == module.id }
}

internal fun withKnownCapabilities(detected: DetectionResult, known: List<KatachiModule>): DetectionResult {
    if (detected !is DetectionResult.TaskListMissing) return detected
    return DetectionResult.TaskListMissing(
        detected.candidates.map { candidate ->
            val capabilities = known.firstOrNull { it.id == candidate.id }?.capabilities.orEmpty()
            if (capabilities.isEmpty()) candidate else candidate.copy(capabilities = capabilities)
        },
    )
}

internal fun emptyReasonOf(result: DetectionResult): EmptyReason = when (result) {
    DetectionResult.NotGradle -> EmptyReason.NotGradle
    DetectionResult.NotSynced -> EmptyReason.NotSynced
    is DetectionResult.NotInstalled -> EmptyReason.NotInstalled(result.taskListMissing)
    is DetectionResult.Outdated -> EmptyReason.Outdated(result.katachiVersion)
    is DetectionResult.Found, is DetectionResult.TaskListMissing -> EmptyReason.NoTemplates
}

internal fun messageOf(e: Exception): String = listOfNotNull(e::class.simpleName, e.message).joinToString(": ")

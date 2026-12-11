package me.tbsten.katachi.intellij.ide

import me.tbsten.katachi.intellij.data.detect.SyncedProjectSource
import me.tbsten.katachi.intellij.data.detect.detectDefinitionModules
import me.tbsten.katachi.intellij.model.DetectionResult
import me.tbsten.katachi.intellij.model.KatachiModule

// The definition modules in the synced data, for before the tool window has loaded any: read once and kept until the next sync ends.
internal class SyncedDefinitionModules(private val syncedProject: SyncedProjectSource) {
    @Volatile private var kept: List<KatachiModule>? = null

    fun get(): List<KatachiModule> = kept ?: read().also { kept = it }

    fun forget() {
        kept = null
    }

    private fun read(): List<KatachiModule> =
        when (val result = sdkCall("detect the katachi definition modules") { detectDefinitionModules(syncedProject.read()) }.getOrNull()) {
            is DetectionResult.Found -> result.modules
            is DetectionResult.TaskListMissing -> result.candidates
            else -> emptyList()
        }
}

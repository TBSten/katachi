package me.tbsten.katachi.intellij.data.sarif

import kotlinx.coroutines.delay
import me.tbsten.katachi.intellij.data.ProjectFileSystem
import me.tbsten.katachi.intellij.model.ModuleId
import me.tbsten.katachi.intellij.model.ViolationModel
import java.nio.file.Path
import java.time.Instant

/** What reading one SARIF file gave. */
internal sealed interface SarifFileRead {
    data class Read(val violations: List<ViolationModel>, val modifiedAt: Instant?) : SarifFileRead

    data object Gone : SarifFileRead

    data class Failed(val reason: String) : SarifFileRead
}

// Reads one SARIF file of a module, again up to [retries] times while it is cut off by katachi writing it.
internal class SarifFileReader(
    private val fileSystem: ProjectFileSystem,
    private val retries: Int,
    private val retryDelayMillis: Long,
) {
    suspend fun read(file: Path, module: ModuleId): SarifFileRead {
        var attempt = 0
        while (true) {
            val text = fileSystem.readText(file) ?: return SarifFileRead.Gone
            val modifiedAt = fileSystem.lastModified(file)
            try {
                return SarifFileRead.Read(parseSarifJson(text, file, module), modifiedAt)
            } catch (e: KatachiMalformedSarifException) {
                // katachi writes the file in place: a read that races the write sees it cut off.
                if (attempt >= retries) return SarifFileRead.Failed(e.message.orEmpty())
            } catch (e: KatachiSarifReadException) {
                return SarifFileRead.Failed(e.message.orEmpty())
            }
            attempt++
            delay(retryDelayMillis)
        }
    }
}

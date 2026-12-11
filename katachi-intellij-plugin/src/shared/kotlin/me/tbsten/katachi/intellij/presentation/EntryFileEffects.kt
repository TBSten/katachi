package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.data.generate.EntryGenerationFailure
import me.tbsten.katachi.intellij.data.generate.EntryGenerationRefusal
import java.nio.file.Path

// What generating one file from the editor notification or the New menu does in the IDE (SingleFileGeneration, E3).
// Defaults do nothing so that the tool window's fakes need not know them. The IDE's implementation overrides
// every one, in a write action where it writes, through sdkCall.
internal interface EntryFileEffects {
    suspend fun createDirectories(directory: Path): Boolean = false

    suspend fun writeProvisionalFile(path: Path, text: String): Boolean = false

    suspend fun currentText(path: Path): CharSequence? = null

    suspend fun hasUnsavedChanges(path: Path): Boolean = false

    suspend fun saveDocument(path: Path): Boolean = false

    suspend fun packageNameOf(directory: Path): String? = null

    suspend fun reloadFromDisk(paths: List<Path>) = Unit

    fun notifyEntryGenerationFailed(failure: EntryGenerationFailure) = Unit

    fun notifyEntryGenerationRefused(refusal: EntryGenerationRefusal) = Unit

    fun provisionalNotice(templateTitle: String): String = "katachi: generating this file from the template $templateTitle\nIf it stays like this, run:"
}

package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.data.generate.OpenAfterGeneration
import me.tbsten.katachi.intellij.model.ConflictChoice
import me.tbsten.katachi.intellij.model.ConflictQuestion
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.GenerationReport
import me.tbsten.katachi.intellij.model.KatachiModule
import java.nio.file.Path

// Implementations drop the effect once the project is closing: no dialog, notification or editor appears for a project that is gone.
internal interface IdeEffects : EntryFileEffects {
    suspend fun saveAllDocuments()

    suspend fun putLocalHistoryLabel(titles: List<String>): String?

    /** A Local History label named [name] as it is; `null` when it could not be put. */
    suspend fun putLocalHistoryLabelNamed(name: String): String? = null

    suspend fun refreshFiles(paths: List<Path>)

    suspend fun openFiles(paths: List<Path>): List<Path>

    suspend fun askConflict(question: ConflictQuestion): ConflictChoice

    fun openAfterGeneration(): OpenAfterGeneration

    fun notifyGenerationFinished(report: GenerationReport)

    fun notifyLoadFailed()

    fun showLog()

    fun syncGradle()

    fun openDocs(page: DocsPage)

    fun copyToClipboard(text: String)

    suspend fun openDeclaration(module: KatachiModule, roleName: String, site: DeclarationSiteRef?) = Unit
}

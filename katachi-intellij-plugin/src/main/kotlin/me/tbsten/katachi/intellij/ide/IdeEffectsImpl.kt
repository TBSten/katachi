package me.tbsten.katachi.intellij.ide

import com.intellij.history.LocalHistory
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.application.writeIntentReadAction
import com.intellij.openapi.externalSystem.importing.ImportSpecBuilder
import com.intellij.openapi.externalSystem.util.ExternalSystemUtil
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.ToolWindowId
import com.intellij.openapi.wm.ToolWindowManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.tbsten.katachi.intellij.data.generate.OpenAfterGeneration
import me.tbsten.katachi.intellij.ide.definition.DeclarationSiteResolver
import me.tbsten.katachi.intellij.ide.definition.ResolvedSite
import me.tbsten.katachi.intellij.ide.gutter.GutterNavigation
import me.tbsten.katachi.intellij.model.ConflictChoice
import me.tbsten.katachi.intellij.model.ConflictQuestion
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.GenerationReport
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.presentation.DocsPage
import me.tbsten.katachi.intellij.presentation.EntryFileEffects
import me.tbsten.katachi.intellij.presentation.IdeEffects
import org.jetbrains.plugins.gradle.util.GradleConstants
import java.awt.datatransfer.StringSelection
import java.nio.file.Path
// SDK failures must not reach the ViewModel as exceptions: that would turn a finished generation into a failed one.
internal class IdeEffectsImpl(
    private val project: Project,
    private val ownSave: OwnSaveMark = OwnSaveMark(),
    private val siteResolver: () -> DeclarationSiteResolver? = { KatachiProjectService.getInstance(project).siteResolver },
    entrySdkProbe: (EntrySdkCall) -> Unit = {},
) : IdeEffects, EntryFileEffects by EntryFileEffectsImpl(project, entrySdkProbe) {
    override suspend fun saveAllDocuments() {
        project.onEdtUnlessDisposed {
            ownSave.around { sdkCall("save all documents") { writeIntentReadAction { FileDocumentManager.getInstance().saveAllDocuments() } } }
        }
    }

    override suspend fun putLocalHistoryLabel(titles: List<String>): String? =
        putLocalHistoryLabelNamed(KatachiBundle.message("localHistory.label", titles.joinToString(", ")))

    override suspend fun putLocalHistoryLabelNamed(name: String): String? {
        val put = project.onEdtUnlessDisposed { sdkCall("put the Local History label \"$name\"") { LocalHistory.getInstance().putSystemLabel(project, name) } }
        return name.takeIf { put?.isSuccess == true }
    }

    override suspend fun refreshFiles(paths: List<Path>) {
        if (paths.isEmpty() || project.isDisposed) return
        withContext(Dispatchers.IO) {
            sdkCall("refresh ${paths.size} generated files in the VFS") {
                val fileSystem = LocalFileSystem.getInstance()
                val loaded = paths.mapNotNull { fileSystem.findFileByNioFile(it) }
                val newParents = paths.filter { fileSystem.findFileByNioFile(it) == null }.mapNotNull(::knownAncestorOf).distinct()
                if (loaded.isNotEmpty()) VfsUtil.markDirtyAndRefresh(false, false, false, *loaded.toTypedArray())
                if (newParents.isNotEmpty()) VfsUtil.markDirtyAndRefresh(false, true, true, *newParents.toTypedArray())
                paths.forEach { fileSystem.refreshAndFindFileByNioFile(it) }
            }
        }
    }

    override suspend fun openFiles(paths: List<Path>): List<Path> {
        if (paths.isEmpty()) return emptyList()
        val files = withContext(Dispatchers.IO) {
            paths.mapNotNull { path ->
                sdkCall("find $path in the VFS") { LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path) }.getOrNull()?.let { path to it }
            }
        }
        return project.onEdtUnlessDisposed {
            // Opening a file selects its tab, so open them all in order and then select the first again.
            val opened = files.filter { (path, file) -> sdkCall("open $path in an editor") { OpenFileDescriptor(project, file).navigateInEditor(project, false) }.getOrNull() == true }
            opened.firstOrNull()?.let { (path, file) -> sdkCall("select $path") { OpenFileDescriptor(project, file).navigateInEditor(project, true) } }
            opened.map { (path, _) -> path }
        }.orEmpty()
    }

    override suspend fun askConflict(question: ConflictQuestion): ConflictChoice =
        project.onEdtUnlessDisposed { ConflictDialogs.ask(project, question) } ?: ConflictChoice.Stop

    override fun openAfterGeneration(): OpenAfterGeneration =
        sdkCall("read the katachi settings") { KatachiSettings.getInstance(project).openAfterGeneration }.getOrDefault(OpenAfterGeneration.First)

    override fun notifyGenerationFinished(report: GenerationReport) = project.laterOnEdt("notify that the generation finished") {
        KatachiNotifications.generationFinished(project, report)
    }

    override fun notifyLoadFailed() = project.laterOnEdt("notify that loading failed") { KatachiNotifications.loadFailed(project) }

    override fun showLog() = project.laterOnEdt("show the Gradle log") {
        val manager = ToolWindowManager.getInstance(project)
        (manager.getToolWindow(ToolWindowId.RUN) ?: manager.getToolWindow(BUILD_TOOL_WINDOW_ID))?.activate(null)
    }

    override fun syncGradle() = project.laterOnEdt("sync the Gradle project") {
        ExternalSystemUtil.refreshProjects(ImportSpecBuilder(project, GradleConstants.SYSTEM_ID))
    }

    override fun openDocs(page: DocsPage) {
        sdkCall("open the documentation") { BrowserUtil.browse(docsUrlOf(page)) }
    }

    override suspend fun openDeclaration(module: KatachiModule, roleName: String, site: DeclarationSiteRef?) {
        val resolved = site?.let { ref ->
            withContext(Dispatchers.IO) { sdkCall("find ${ref.fileName} of the definition") { siteResolver()?.resolve(module, ref) }.getOrNull() }
        }
        if (resolved !is ResolvedSite.Found) {
            project.warnBalloon(KatachiBundle.message("gutter.notFound", roleName))
            return
        }
        project.onEdtUnlessDisposed { GutterNavigation(project) { project.warnBalloon(it) }.openLine(resolved.file, resolved.line) }
    }

    override fun copyToClipboard(text: String) {
        sdkCall("copy to the clipboard") { CopyPasteManager.getInstance().setContents(StringSelection(text)) }
    }

}

private fun knownAncestorOf(path: Path): VirtualFile? {
    val fileSystem = LocalFileSystem.getInstance()
    var current: Path? = path.parent
    while (current != null) {
        fileSystem.findFileByNioFile(current)?.let { return it }
        current = current.parent
    }
    return null
}

internal fun docsUrlOf(page: DocsPage, language: String = KatachiBundle.message("toolWindow.language")): String {
    val prefix = if (language == "ja") "ja/" else ""
    return DOCS_ROOT + prefix + when (page) {
        DocsPage.WritingTemplates -> "guides/generate-code-from-template/"
        DocsPage.Install, DocsPage.Update -> "get-started/first-architecture/"
    }
}

private const val DOCS_ROOT = "https://tbsten.github.io/katachi/"

// ToolWindowId has no constant for the Build tool window.
private const val BUILD_TOOL_WINDOW_ID = "Build"

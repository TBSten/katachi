package me.tbsten.katachi.intellij.ide

import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.application.readAction
import com.intellij.openapi.application.writeIntentReadAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.tbsten.katachi.intellij.data.NioProjectFileSystem
import me.tbsten.katachi.intellij.data.generate.EntryGenerationFailure
import me.tbsten.katachi.intellij.data.generate.EntryGenerationRefusal
import me.tbsten.katachi.intellij.presentation.EntryFileEffects
import java.io.IOException
import java.nio.file.Path

// The files and documents of generating one file from an entry. [entrySdkProbe] lets a test make an SDK call fail.
internal class EntryFileEffectsImpl(
    private val project: Project,
    private val entrySdkProbe: (EntrySdkCall) -> Unit = {},
) : EntryFileEffects {
    override suspend fun createDirectories(directory: Path): Boolean = project.onEdtUnlessDisposed {
        sdkCall("create the directory $directory") {
            entrySdkProbe(EntrySdkCall.WriteAction)
            writeIntentReadAction {
                WriteAction.compute<VirtualFile?, IOException> { VfsUtil.createDirectoryIfMissing(directory.toString()) }
            } ?: throw IOException("The VFS did not create $directory")
        }.isSuccess
    } == true

    override suspend fun writeProvisionalFile(path: Path, text: String): Boolean {
        val file = project.onEdtUnlessDisposed {
            sdkCall("write the provisional file $path") {
                entrySdkProbe(EntrySdkCall.WriteAction)
                writeIntentReadAction { WriteAction.compute<VirtualFile, IOException> { writeFile(path, text) } }
            }.getOrNull()
        } ?: return false
        val opened = project.onEdtUnlessDisposed {
            sdkCall("open $path in an editor") {
                entrySdkProbe(EntrySdkCall.Editor)
                OpenFileDescriptor(project, file).navigateInEditor(project, true)
            }.getOrNull() == true
        }
        if (opened == false) project.warnBalloon(KatachiBundle.message("generate.failed.open", path.fileName.toString()))
        return true
    }

    // Call inside a write action.
    private fun writeFile(path: Path, text: String): VirtualFile {
        val directory = VfsUtil.createDirectoryIfMissing(path.parent.toString()) ?: throw IOException("The VFS did not create ${path.parent}")
        val name = path.fileName.toString()
        val file = directory.findChild(name) ?: directory.createChildData(this, name)
        VfsUtil.saveText(file, text)
        return file
    }

    override suspend fun currentText(path: Path): CharSequence? = withContext(Dispatchers.IO) {
        val shown = sdkCall("read the Document of $path") {
            readAction { cachedDocumentOf(path)?.immutableCharSequence }
        }.getOrNull()
        shown ?: NioProjectFileSystem.readText(path)
    }

    override suspend fun hasUnsavedChanges(path: Path): Boolean = withContext(Dispatchers.IO) {
        sdkCall("ask whether $path has unsaved changes") {
            readAction { cachedDocumentOf(path)?.let { FileDocumentManager.getInstance().isDocumentUnsaved(it) } == true }
        }.getOrDefault(true)
    }

    override suspend fun saveDocument(path: Path): Boolean = project.onEdtUnlessDisposed {
        sdkCall("save $path") {
            writeIntentReadAction { cachedDocumentOf(path)?.let { FileDocumentManager.getInstance().saveDocument(it) } }
        }.isSuccess
    } == true

    override suspend fun packageNameOf(directory: Path): String? = withContext(Dispatchers.IO) {
        sdkCall("find the package of $directory") { readAction { packageOfDirectory(project, directory) } }.getOrNull()
    }

    override suspend fun reloadFromDisk(paths: List<Path>) {
        if (paths.isEmpty()) return
        project.onEdtUnlessDisposed {
            for (path in paths) {
                sdkCall("reload $path from disk") {
                    val documents = FileDocumentManager.getInstance()
                    val document = cachedDocumentOf(path) ?: return@sdkCall
                    val disk = NioProjectFileSystem.readText(path) ?: return@sdkCall
                    if (!documents.isDocumentUnsaved(document) && !document.immutableCharSequence.contentEquals(disk)) {
                        writeIntentReadAction { documents.reloadFromDisk(document, project) }
                    }
                }
            }
        }
    }

    override fun notifyEntryGenerationFailed(failure: EntryGenerationFailure) = project.warnBalloon(entryFailureText(failure))

    override fun notifyEntryGenerationRefused(refusal: EntryGenerationRefusal) = project.warnBalloon(entryRefusalText(refusal))

    override fun provisionalNotice(templateTitle: String): String =
        KatachiBundle.message("generate.provisional.header", templateTitle) + "\n" + KatachiBundle.message("generate.provisional.command")
}

/** The SDK calls of [EntryFileEffectsImpl] a test can make fail. */
internal enum class EntrySdkCall {
    WriteAction,

    Editor,
}

private fun cachedDocumentOf(path: Path): Document? =
    LocalFileSystem.getInstance().findFileByNioFile(path)?.let { FileDocumentManager.getInstance().getCachedDocument(it) }

package me.tbsten.katachi.intellij.ide.debug

import com.intellij.codeInsight.daemon.impl.DaemonCodeAnalyzerEx
import com.intellij.codeInsight.daemon.impl.HighlightInfo
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import me.tbsten.katachi.intellij.ide.sdkCall
import java.nio.file.Paths

// What the debug readers share: the open file of a path, its text editor and highlights, and running on the EDT.

/** A file open in the IDE, with its document. */
internal class OpenedFile(val file: VirtualFile, val document: Document)

/** [path] when the IDE has its document; null otherwise. */
internal fun openedFile(path: String): OpenedFile? {
    val file = LocalFileSystem.getInstance().findFileByNioFile(Paths.get(path)) ?: return null
    val document = FileDocumentManager.getInstance().getCachedDocument(file) ?: return null
    return OpenedFile(file, document)
}

/** The first text editor [path] is open in. */
internal fun Project.textEditorOf(path: String): Editor? {
    val file = LocalFileSystem.getInstance().findFileByNioFile(Paths.get(path)) ?: return null
    return FileEditorManager.getInstance(this).getEditors(file).filterIsInstance<TextEditor>().firstOrNull()?.editor
}

/** Every highlight of [opened]'s document. */
internal fun Project.highlightsOf(opened: OpenedFile): List<HighlightInfo> = sdkCall("read the highlights") {
    val found = mutableListOf<HighlightInfo>()
    DaemonCodeAnalyzerEx.processHighlights(opened.document, this, null, 0, opened.document.textLength) { found += it; true }
    found
}.getOrDefault(emptyList())

internal fun onEdt(block: () -> Unit) = ApplicationManager.getApplication().invokeAndWait(block)

internal fun <T> onEdtResult(block: () -> T): T {
    var result: Result<T>? = null
    ApplicationManager.getApplication().invokeAndWait { result = runCatching(block) }
    return (result ?: throw IllegalStateException("the EDT did not run the block")).getOrThrow()
}

/** The text on one line of the bridge's answer: a line break becomes a backslash and `n`. */
internal fun String.oneLine(): String = replace("\n", "\\n")

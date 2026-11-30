package me.tbsten.katachi.intellij.ide.spike

import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.impl.FileDocumentManagerImpl
import com.intellij.openapi.fileEditor.impl.MemoryDiskConflictResolver
import com.intellij.openapi.editor.Document
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.PlatformTestUtil
import kotlinx.coroutines.async
import me.tbsten.katachi.intellij.ide.IdeEffectsImpl
import me.tbsten.katachi.intellij.ide.KatachiIdeTestBase
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList

internal abstract class VfsSpikeTestBase : KatachiIdeTestBase() {
    internal val effects get() = IdeEffectsImpl(project)

    internal val documents get() = FileDocumentManager.getInstance()

    // A test that leaves a Document unsaved (the "keep memory changes" answer) made the next conflict go
    // unasked (run10); dropping them keeps the tests independent.
    override fun tearDown() {
        try {
            val unsaved = documents.unsavedDocuments
            if (unsaved.isNotEmpty()) spike("tearDown.unsavedDropped", unsaved.size)
            WriteAction.run<Throwable> { (documents as FileDocumentManagerImpl).dropAllUnsavedDocuments() }
        } finally {
            super.tearDown()
        }
    }

    /**
     * MemoryDiskConflictResolver.beforeContentChange only records the conflict and asks through
     * Application.invokeLater (javap of 261), so the question can come after refreshFiles has returned and after
     * one dispatchAllEventsInIdeEventQueue (the full test run once saw none: logs/ide-S2-test-all.log).
     */
    internal fun RecordingConflictResolver.awaitAsked(key: String) {
        val start = System.nanoTime()
        try {
            PlatformTestUtil.waitWithEventsDispatching("conflict question", { asked.isNotEmpty() }, 5)
        } catch (e: Throwable) {
            spike("$key.awaitAsked.timeout", "${e.javaClass.name}: ${e.message}")
        }
        spike("$key.awaitAsked.ms", (System.nanoTime() - start) / 1_000_000)
    }

    internal fun <T> run(block: suspend () -> T): T {
        val deferred = scope.async { block() }
        PlatformTestUtil.waitWithEventsDispatching("effect", { deferred.isCompleted }, 10)
        @Suppress("OPT_IN_USAGE")
        return deferred.getCompleted()
    }

    /** The provisional file as E3 would write it: missing directories, VfsUtil.saveText, open. */
    internal fun writeProvisional(path: Path, text: String): VirtualFile {
        val file = WriteAction.compute<VirtualFile, Throwable> {
            val dir = VfsUtil.createDirectoryIfMissing(path.parent.toString()) ?: throw AssertionError("no dir")
            val child = dir.findChild(path.fileName.toString()) ?: dir.createChildData(this, path.fileName.toString())
            VfsUtil.saveText(child, text)
            child
        }
        FileEditorManager.getInstance(project).openFile(file, true)
        return file
    }
}

/**
 * Answers the "File Cache Conflict" question the IDE asks when a file with unsaved changes changes on
 * disk. [reload] `null` keeps the test platform's answer (throwing), recorded in [thrown].
 */
internal class RecordingConflictResolver(private val reload: Boolean?) : MemoryDiskConflictResolver() {
    val asked: MutableList<VirtualFile> = CopyOnWriteArrayList()
    val thrown: MutableList<Throwable> = CopyOnWriteArrayList()

    override fun askReloadFromDisk(file: VirtualFile, document: Document): Boolean {
        asked += file
        if (reload != null) return reload
        return try {
            super.askReloadFromDisk(file, document)
        } catch (e: IllegalStateException) {
            thrown += e
            false
        }
    }
}

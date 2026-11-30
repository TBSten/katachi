package me.tbsten.katachi.intellij.ide.spike

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.extensions.impl.ExtensionPointImpl
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.fileEditor.impl.text.AsyncEditorLoader
import com.intellij.testFramework.EditorTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.EditorNotificationProvider
import com.intellij.ui.EditorNotifications
import com.intellij.ui.EditorNotificationsImpl
import me.tbsten.katachi.intellij.ide.KatachiIdeTestBase
import com.intellij.util.ThrowableRunnable
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.function.Function
import javax.swing.JComponent

internal abstract class NotificationSpikeTestBase : KatachiIdeTestBase() {
    internal lateinit var provider: RecordingProvider

    internal val notifications get() = EditorNotifications.getInstance(project) as EditorNotificationsImpl

    override fun setUp() {
        super.setUp()
        provider = RecordingProvider()
        // Only ours: the bundled Vue plugin's provider throws NoClassDefFoundError in this IDE build, an Error
        // that cancels the whole update job before later providers run (run9 log). maskAll replaces the list.
        @Suppress("UNCHECKED_CAST")
        (EditorNotificationProvider.EP_NAME.getPoint(project) as ExtensionPointImpl<EditorNotificationProvider>).maskAll(listOf(provider), testRootDisposable, true)
    }

    // Opening an editor starts the bundled Vue LSP support, which logs an error in this IDE build; only
    // tearDown is wrapped by AnalysisTestBase, so the test body is wrapped here too.
    override fun runTestRunnable(testRunnable: ThrowableRunnable<Throwable>) {
        ignoreUnrelatedLoggedErrors { super.runTestRunnable(testRunnable) }
    }

    internal fun openReal(name: String, text: String): Pair<VirtualFile, FileEditor> {
        val path = root.resolve("feature/src/main/kotlin/$name")
        Files.createDirectories(path.parent)
        Files.writeString(path, text)
        val file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path) ?: throw AssertionError("not in VFS")
        val editors = FileEditorManager.getInstance(project).openFile(file, true)
        spike("b.editors", editors.map { it.javaClass.name })
        val editor = editors.single()
        val textEditor = (editor as TextEditor).editor
        spike("b.headlessEnvironment", ApplicationManager.getApplication().isHeadlessEnvironment)
        spike("b.loadedRightAfterOpen", AsyncEditorLoader.isEditorLoaded(textEditor))
        // The platform computes notifications only for loaded text editors (EditorNotificationsImpl.getEditors).
        EditorTestUtil.waitForLoading(textEditor)
        spike("b.loadedAfterWait", AsyncEditorLoader.isEditorLoaded(textEditor))
        return file to editor
    }

    /** The panel after the pending updates; asks for one for [file] first when opening did not compute any. */
    internal fun panelOf(editor: FileEditor, file: VirtualFile? = null): JComponent? {
        settle()
        if (file != null) {
            spike("b.callsAfterOpenOnly", provider.calls.size)
            spike("b.fileEditorManager", FileEditorManager.getInstance(project).javaClass.name)
            spike("b.allEditorList", FileEditorManager.getInstance(project).getAllEditorList(file).size)
            if (provider.calls.isEmpty()) {
                notifications.updateNotifications(file)
                settle()
                spike("b.callsAfterExplicitUpdate", provider.calls.size)
            }
        }
        return notifications.getNotificationPanels(editor).entries.firstOrNull { it.key == RecordingProvider::class.java }?.value
    }

    /** updateNotifications launches on the EDT, so pump it before waiting for the jobs it starts. */
    internal fun settle() {
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        notifications.completeAsyncTasks()
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
    }
}

/** Shows a panel for files named `Spike*`, recording where and what it could read. */
internal class RecordingProvider : EditorNotificationProvider, DumbAware {
    data class Call(val edt: Boolean, val readAllowed: Boolean, val cached: String?, val document: String?, val error: Throwable?)

    val calls: MutableList<Call> = CopyOnWriteArrayList()
    val appliedOnEdt: MutableList<Boolean> = CopyOnWriteArrayList()

    @Volatile var clicked: Int = 0

    override fun collectNotificationData(project: Project, file: VirtualFile): Function<in FileEditor, out JComponent?>? {
        if (!file.name.startsWith("Spike")) return null
        val app = ApplicationManager.getApplication()
        val documents = FileDocumentManager.getInstance()
        val call = try {
            val cached = documents.getCachedDocument(file)?.charsSequence?.toString()
            val document = documents.getDocument(file)?.charsSequence?.toString()
            Call(app.isDispatchThread, app.isReadAccessAllowed, cached, document, null)
        } catch (e: Throwable) {
            Call(app.isDispatchThread, app.isReadAccessAllowed, null, null, e)
        }
        calls += call
        return Function { editor ->
            appliedOnEdt += ApplicationManager.getApplication().isDispatchThread
            EditorNotificationPanel(editor, EditorNotificationPanel.Status.Info).apply {
                text = "spike: ${call.document?.length}"
                createActionLabel("Create") { clicked++ }
            }
        }
    }
}

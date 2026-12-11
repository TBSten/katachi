package me.tbsten.katachi.intellij.ide.notification

import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.EditorTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.EditorNotifications
import com.intellij.ui.EditorNotificationsImpl
import com.intellij.ui.HyperlinkLabel
import com.intellij.ui.InplaceButton
import com.intellij.util.ui.UIUtil
import me.tbsten.katachi.intellij.ide.KatachiBundle
import java.nio.file.Files
import java.nio.file.Path

/**
 * The editors over [EditorNotificationWorldTestBase]'s world: files written and opened under the test's root, and the
 * notification panels the platform put on them once its pending updates are done.
 */
internal abstract class EditorNotificationTestBase : EditorNotificationWorldTestBase() {
    private val notifications get() = EditorNotifications.getInstance(project) as EditorNotificationsImpl

    fun write(relative: String, text: String): VirtualFile {
        val path = root.resolve(relative)
        Files.createDirectories(path.parent)
        Files.writeString(path, text)
        return LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path) ?: throw AssertionError("Not in the VFS: $path")
    }

    /** Opens [file] in an editor, loaded, as the platform needs for notifications. */
    fun open(file: VirtualFile): FileEditor {
        val editor = FileEditorManager.getInstance(project).openFile(file, true).single()
        EditorTestUtil.waitForLoading((editor as TextEditor).editor)
        return editor
    }

    fun open(relative: String, text: String): FileEditor = open(write(relative, text))

    /** The editor [file] is open in. */
    fun editorOf(file: VirtualFile): FileEditor =
        FileEditorManager.getInstance(project).getEditors(file).firstOrNull() ?: throw AssertionError("Not open: ${file.path}")

    fun close(file: VirtualFile) = FileEditorManager.getInstance(project).closeFile(file)

    fun reopen(file: VirtualFile): FileEditor {
        close(file)
        return open(file)
    }

    /** Lets the platform finish its pending notification updates: they start on the EDT, then run in the background. */
    fun settleNotifications() {
        repeat(SETTLE_ATTEMPTS) { attempt ->
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
            try {
                notifications.completeAsyncTasks()
            } catch (e: IllegalStateException) {
                // completeAsyncTasks ends with `check(no update pending)`: an update the refresher starts from the background
                // (the redraw after an edit, a ledger change) can land after its last wait and fail it; wait for that one too (KATACHI-309).
                if (e.message != PLATFORM_CHECK_FAILED || attempt == SETTLE_ATTEMPTS - 1) throw e
                return@repeat
            }
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
            return
        }
    }

    /** katachi's panel on [editor] once the pending updates are done; `null` when there is none. */
    fun panelOf(editor: FileEditor): EditorNotificationPanel? {
        settleNotifications()
        return notifications.getNotificationPanels(editor).entries.firstOrNull { it.key == KatachiEditorNotificationProvider::class.java }?.value as EditorNotificationPanel?
    }

    /** The panel of the no-role notification on [editor] once the pending updates are done; `null` when there is none. */
    fun noRolePanelOf(editor: FileEditor): EditorNotificationPanel? {
        settleNotifications()
        return notifications.getNotificationPanels(editor).entries.firstOrNull { it.key == NoRoleNotificationProvider::class.java }?.value as EditorNotificationPanel?
    }

    /**
     * The no-role panel on [editor] as it is now, without waiting for the platform's pending work: the platform's wait
     * (`completeAsyncTasks`) fails when an update starts while it waits, as the delayed redraws after a definition change do.
     * Poll this under `waitWithEventsDispatching`; ask [noRolePanelOf] only when nothing is on its way.
     */
    fun peekNoRolePanel(editor: FileEditor): EditorNotificationPanel? =
        notifications.getNotificationPanels(editor).entries.firstOrNull { it.key == NoRoleNotificationProvider::class.java }?.value as EditorNotificationPanel?

    fun updateAll() {
        notifications.updateAllNotifications()
        settleNotifications()
    }

    fun path(relative: String): Path = root.resolve(relative)

    private companion object {
        const val SETTLE_ATTEMPTS = 5

        /** What Kotlin's `check(Boolean)` without a message throws with. */
        const val PLATFORM_CHECK_FAILED = "Check failed."
    }
}

/** The links of the panel ([Create] or [View Template]); ⚙ and × are buttons, not links. */
internal val EditorNotificationPanel.links: List<HyperlinkLabel> get() = UIUtil.findComponentsOfType(this, HyperlinkLabel::class.java)

internal fun EditorNotificationPanel.link(key: String): HyperlinkLabel =
    findLabelByName(KatachiBundle.message(key)) ?: throw AssertionError("No link ${KatachiBundle.message(key)} in $text")

/**
 * ⚙ or ×: an [InplaceButton] found by its tooltip ([key] of KatachiBundle). `doClick()` presses it
 * as a mouse click would (contract.md: how tests press the notification's buttons).
 */
internal fun EditorNotificationPanel.button(key: String): InplaceButton {
    val tooltip = KatachiBundle.message(key)
    return UIUtil.findComponentsOfType(this, InplaceButton::class.java).singleOrNull { it.toolTipText == tooltip }
        ?: throw AssertionError("No button '$tooltip' in $text")
}

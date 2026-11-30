package me.tbsten.katachi.intellij.ide.spike

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.ui.EditorNotificationPanel
import kotlinx.coroutines.async
import me.tbsten.katachi.intellij.ide.IdeEffectsImpl
import java.nio.file.Files

/** S2 (b)(c): the editor notification over a real file of LocalFileSystem. */
internal class NotificationSpikeTest : NotificationSpikeTestBase() {
    // covers: 論点13
    fun `test b 実在するファイルを開くと通知が出て collectNotificationData は BGT で読み取りロックを持って Document を読める`() {
        val (file, editor) = openReal("SpikeEmpty.kt", "package com.example\n")

        val panel = panelOf(editor, file)
        spike("b.panels", notifications.getNotificationPanels(editor).keys.map { it.name })
        spike("b.calls", provider.calls)
        spike("b.panelText", (panel as? EditorNotificationPanel)?.text)

        assertTrue("collectNotificationData was called", provider.calls.isNotEmpty())
        val call = provider.calls.last()
        assertFalse("not on the EDT", call.edt)
        assertTrue("read access", call.readAllowed)
        assertNull(call.error)
        assertEquals("package com.example\n", call.document)
        assertTrue(panel is EditorNotificationPanel)
        assertEquals("spike: 20", (panel as EditorNotificationPanel).text)
        spike("b.functionAppliedOnEdt", provider.appliedOnEdt)
        assertEquals(listOf(true), provider.appliedOnEdt.distinct())
    }

    // covers: 論点13
    fun `test b 通知のリンクを doClick で押せる`() {
        val (file, editor) = openReal("SpikeLink.kt", "")

        val panel = panelOf(editor, file) as EditorNotificationPanel
        panel.findLabelByName("Create")?.doClick() ?: throw AssertionError("no link")

        assertEquals(1, provider.clicked)
    }

    // covers: 論点13
    fun `test b collectNotificationData が null を返すファイルには通知が出ない`() {
        val (file, editor) = openReal("Other.kt", "")

        assertNull(panelOf(editor, file))
    }

    // covers: 論点13
    fun `test c 保存していない Document の編集では通知は再計算されない`() {
        val (file, editor) = openReal("SpikeEdit.kt", "")
        panelOf(editor, file)
        val before = provider.calls.size
        val document = FileDocumentManager.getInstance().getDocument(file) ?: throw AssertionError("no document")

        WriteCommandAction.runWriteCommandAction(project) { document.setText("class Typed\n") }
        val panel = panelOf(editor) as EditorNotificationPanel

        spike("c.callsBefore", before)
        spike("c.callsAfterEdit", provider.calls.size)
        spike("c.panelTextAfterEdit", panel.text)
        assertEquals(before, provider.calls.size)
        assertEquals("spike: 0", panel.text)
    }

    // covers: 論点13
    fun `test c 編集の後に updateNotifications を呼ぶと未保存の中身で再計算される`() {
        val (file, editor) = openReal("SpikeUpdate.kt", "")
        panelOf(editor, file)
        val document = FileDocumentManager.getInstance().getDocument(file) ?: throw AssertionError("no document")

        WriteCommandAction.runWriteCommandAction(project) { document.setText("class Typed\n") }
        notifications.updateNotifications(file)
        val panel = panelOf(editor) as EditorNotificationPanel

        spike("c.update.lastCall", provider.calls.last())
        assertEquals("class Typed\n", provider.calls.last().document)
        assertEquals("class Typed\n", provider.calls.last().cached)
        assertEquals("spike: 12", panel.text)
        assertTrue(FileDocumentManager.getInstance().isFileModified(file))
    }

    // covers: 論点13
    fun `test c 外から書き換わって refreshFiles で読み直しても通知は再計算されない`() {
        val (file, editor) = openReal("SpikeExternal.kt", "")
        panelOf(editor, file)
        val before = provider.calls.size
        val path = file.toNioPath()

        Files.writeString(path, "class Generated\n")
        val deferred = scope.async { IdeEffectsImpl(project).refreshFiles(listOf(path)) }
        PlatformTestUtil.waitWithEventsDispatching("refresh", { deferred.isCompleted }, 10)
        val panel = panelOf(editor) as EditorNotificationPanel

        spike("c.external.callsBefore", before)
        spike("c.external.callsAfter", provider.calls.size)
        spike("c.external.documentText", FileDocumentManager.getInstance().getDocument(file)?.text)
        assertEquals("class Generated\n", FileDocumentManager.getInstance().getDocument(file)?.text)
        assertEquals(before, provider.calls.size)
        assertEquals("spike: 0", panel.text)
    }

    // covers: 論点13
    fun `test c 保存すると通知は再計算されるか`() {
        val (file, editor) = openReal("SpikeSave.kt", "")
        panelOf(editor, file)
        val before = provider.calls.size
        val document = FileDocumentManager.getInstance().getDocument(file) ?: throw AssertionError("no document")

        WriteCommandAction.runWriteCommandAction(project) { document.setText("class Saved\n") }
        ApplicationManager.getApplication().runWriteAction { FileDocumentManager.getInstance().saveDocument(document) }
        panelOf(editor)

        spike("c.save.callsBefore", before)
        spike("c.save.callsAfter", provider.calls.size)
    }
}

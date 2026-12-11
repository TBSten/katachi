package me.tbsten.katachi.intellij.ide.spike

import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.impl.FileDocumentManagerImpl
import com.intellij.openapi.editor.Document
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.testFramework.PlatformTestUtil
import java.nio.file.Files

/** a3: saveText on an unsaved Document. */
internal class VfsSpikeDocumentTest : VfsSpikeTestBase() {
    // covers: 論点16
    fun `test a3 未保存の Document に saveText で書くと同じ衝突になる`() {
        val path = root.resolve("Overwrite.kt")
        val file = writeProvisional(path, "// v1\n")
        val document = documents.getDocument(file) ?: throw AssertionError("no document")
        WriteCommandAction.runWriteCommandAction(project) { document.setText("// user typing\n") }
        val resolver = RecordingConflictResolver(reload = false)
        (documents as FileDocumentManagerImpl).setAskReloadFromDisk(testRootDisposable, resolver)

        WriteAction.run<Throwable> { VfsUtil.saveText(file, "// v2 by saveText\n") }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        resolver.awaitAsked("a3.saveTextOverDirty")

        spike("a3.saveTextOverDirty.asked", resolver.asked.map { it.name })
        assertEquals(listOf(file), resolver.asked)
        assertEquals("// user typing\n", document.text)
        assertEquals("// v2 by saveText\n", Files.readString(path))
    }
}

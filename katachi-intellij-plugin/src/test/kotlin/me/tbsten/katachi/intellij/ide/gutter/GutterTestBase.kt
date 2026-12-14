package me.tbsten.katachi.intellij.ide.gutter

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.LineMarkerProvider
import com.intellij.codeInsight.daemon.impl.DaemonCodeAnalyzerImpl
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.SyntaxTraverser

/**
 * What the daemon drew over [GutterWorldTestBase]'s world: the katachi ◆ of the open file and their menus, drawn by a
 * restart from the test ([redrawn]), by the real refresher ([redrawnByRefresher]) or asked of the provider directly.
 */
internal abstract class GutterTestBase : GutterWorldTestBase() {
    /** Opens [text] as [fileName] and returns the katachi ◆ the daemon drew. */
    fun drawn(fileName: String, text: String): List<DrawnMark> {
        open(fileName, text)
        return redrawn()
    }

    /**
     * The katachi ◆ of the open file after the daemon ran again. The test restarts the daemon itself, which stands for
     * [HighlightingRefresher] (the daemon does not recompute an unchanged file by itself); [redrawnByRefresher] leaves
     * that to the real one.
     */
    fun redrawn(): List<DrawnMark> {
        // What the test draws by itself it has looked at: the refresher owes what changes from here on, also while this draw runs
        // (a load that ends during it is a change the refresher must draw, which the next wait is for).
        refresherWatch.reset()
        DaemonCodeAnalyzer.getInstance(project).restart(myFixture.file, "katachi test: the fake's answer changed")
        myFixture.doHighlighting()
        return markersDrawn()
    }

    /**
     * The katachi ◆ of the open file with no restart from the test: the real [HighlightingRefresher] restarts the daemon
     * when a state changed (the wait is on its record, see [RefresherWatch]), and an edit makes the daemon run by itself. A ◆
     * that is still old after a change means the refresher did not reach the open file.
     */
    fun redrawnByRefresher(): List<DrawnMark> {
        refresherWatch.settle()
        myFixture.doHighlighting()
        return markersDrawn()
    }

    private fun markersDrawn(): List<DrawnMark> = DaemonCodeAnalyzerImpl.getLineMarkers(myFixture.editor.document, project)
        .filter { it.lineMarkerTooltip?.startsWith("katachi:") == true }
        .map(::drawnOf)
        .sortedBy { it.line }

    /** The menus of the katachi ◆ the daemon drew in the open file, top to bottom. */
    fun menus(): List<GutterMenu> = DaemonCodeAnalyzerImpl.getLineMarkers(myFixture.editor.document, project)
        .filter { it.lineMarkerTooltip?.startsWith("katachi:") == true }
        .sortedBy { it.startOffset }
        .mapNotNull { it.navigationHandler as? GutterMenu }

    /** What the provider gives for every element of [file] at once, as the daemon would ask it; works in dumb mode and for `.kts`. */
    fun collectedDirectly(file: PsiFile, using: LineMarkerProvider = provider): List<DrawnMark> =
        collectedInfos(file, using).map(::drawnOf).sortedBy { it.line }

    /** [collectedDirectly] before it is read as [DrawnMark]. */
    fun collectedInfos(file: PsiFile, using: LineMarkerProvider = provider): List<LineMarkerInfo<*>> {
        val elements = SyntaxTraverser.psiTraverser(file).toList()
        val result = mutableListOf<LineMarkerInfo<*>>()
        runReadActionBlocking { using.collectSlowLineMarkers(elements.toMutableList(), result) }
        return result.sortedBy { it.startOffset }
    }

    /** Saves every Document. Not a lambda in a test: JUnit 3 reads a no-argument `test…$lambda` method as a test that is not public. */
    fun saveAll() = WriteCommandAction.runWriteCommandAction(project) {
        // A save with nothing to write leaves the file's time alone, as the VFS does.
        val edited = myFixture.file?.virtualFile?.let { FileDocumentManager.getInstance().isFileModified(it) } == true
        FileDocumentManager.getInstance().saveAllDocuments()
        if (edited) writtenAt = tick()
    }

    /** Types [text] at the start of the open file without saving it. */
    fun typeAtStart(text: String) = WriteCommandAction.runWriteCommandAction(project) { myFixture.editor.document.insertString(0, text) }

    private fun drawnOf(info: LineMarkerInfo<*>): DrawnMark {
        val element: PsiElement? = info.element
        val document = myFixture.editor.document
        return DrawnMark(
            line = document.getLineNumber(info.startOffset) + 1,
            leaf = element?.text.orEmpty(),
            tooltip = info.lineMarkerTooltip,
            isLeaf = element?.firstChild == null,
            hasMenu = info.navigationHandler != null,
        )
    }
}

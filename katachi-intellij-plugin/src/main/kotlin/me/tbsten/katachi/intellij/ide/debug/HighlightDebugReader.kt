package me.tbsten.katachi.intellij.ide.debug

import com.intellij.codeInsight.daemon.impl.HighlightInfo
import com.intellij.codeInsight.intention.IntentionAction
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.CommandProcessor
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.HyperlinkLabel
import com.intellij.util.ui.UIUtil
import me.tbsten.katachi.intellij.ide.sdkCall
import java.awt.Component
import java.awt.Container
import java.awt.Window
import java.nio.file.Paths

// The katachi highlights, banners and quick fixes of a file, for the debug bridge.
internal class HighlightDebugReader(private val project: Project, private val onScreen: (Component) -> Boolean = { it.isShowing }) {
    fun describeHighlights(path: String): String {
        val opened = openedFile(path) ?: return "highlights=$path\nopen=false"
        // The editors the file-level highlights hang on are the EDT's: the daemon's own readers are called there.
        val lines = onEdtResult {
            ApplicationManager.getApplication().runReadAction<List<String>> {
                project.highlightsOf(opened).filter { it.description?.contains("katachi: ") == true }
                    .sortedWith(compareBy({ it.startOffset }, { it.description }))
                    .map { info ->
                        val range = if (isBanner(info)) "file" else rangeOf(opened.document, TextRange(info.startOffset, info.endOffset))
                        "highlight=${info.severity.name}|$range|${info.description.orEmpty().oneLine()}|${fixesOf(info).joinToString(";") { it.oneLine() }}"
                    }
            }
        }
        return (listOf("highlights=$path", "open=true", "count=${lines.size}") + lines).joinToString("\n")
    }

    fun describeBanners(path: String): String {
        val file = LocalFileSystem.getInstance().findFileByNioFile(Paths.get(path)) ?: return "banners=$path\ncount=0"
        val lines = onEdtResult {
            sdkCall("read the katachi banners") {
                bannerPanelsOf(file).filter { it.text.contains("katachi: ") && onScreen(it) }.map { bannerLine(it) }
            }.getOrDefault(emptyList())
        }
        return (listOf("banners=$path", "count=${lines.size}") + lines).joinToString("\n")
    }

    private fun bannerLine(panel: EditorNotificationPanel): String =
        "banner=${panel.text.oneLine()}|${UIUtil.findComponentsOfType(panel, HyperlinkLabel::class.java).joinToString(";") { it.text.oneLine() }}"

    internal fun bannerPanelsOf(file: VirtualFile): List<EditorNotificationPanel> {
        val manager = FileEditorManager.getInstance(project)
        val others = manager.allEditors.filter { it.file != file }.map { it.component }
        return manager.getAllEditors(file).flatMap { editor ->
            var top: Container = editor.component
            while (true) {
                val parent = top.parent ?: break
                if (parent is Window || others.any { parent.isAncestorOf(it) }) break
                top = parent
            }
            panelsUnder(top)
        }.distinct()
    }

    private fun panelsUnder(node: Component): List<EditorNotificationPanel> =
        (if (node is EditorNotificationPanel) listOf(node) else emptyList()) +
            ((node as? Container)?.components.orEmpty().flatMap { panelsUnder(it) })

    fun applyFix(path: String, line: Int, prefix: String): String {
        val opened = openedFile(path) ?: return "applied=none"
        val editor = project.textEditorOf(path)
        val psiFile = onEdtResult {
            sdkCall("find the file of the katachi fix") {
                ApplicationManager.getApplication().runReadAction<PsiFile?> { PsiManager.getInstance(project).findFile(opened.file) }
            }.getOrNull()
        } ?: return "applied=none"
        val fix = onEdtResult {
            sdkCall("find the katachi fix") {
                ApplicationManager.getApplication().runReadAction<IntentionAction?> {
                    var found: IntentionAction? = null
                    project.highlightsOf(opened)
                        .filter { it.description?.contains("katachi: ") == true && opened.document.getLineNumber(it.startOffset) + 1 == line }
                        .forEach { info ->
                            info.findRegisteredQuickFix<Any?> { descriptor, _ ->
                                val action = descriptor.action
                                if (found == null && action.text.startsWith(prefix) && action.isAvailable(project, editor, psiFile)) found = action
                                null
                            }
                        }
                    found
                }
            }.getOrNull()
        } ?: return "applied=none"
        ApplicationManager.getApplication().invokeLater {
            sdkCall("apply the katachi fix ${fix.text}") {
                CommandProcessor.getInstance().executeCommand(project, { fix.invoke(project, editor, psiFile) }, fix.text, null)
            }
        }
        return "applied=${fix.text.oneLine()}"
    }

    private fun isBanner(info: HighlightInfo): Boolean =
        sdkCall("ask whether a highlight is a banner") { HighlightInfo::class.java.getMethod("isFileLevelAnnotation").invoke(info) as Boolean }.getOrDefault(false)

    private fun fixesOf(info: HighlightInfo): List<String> {
        val found = mutableListOf<String>()
        info.findRegisteredQuickFix<Any?> { descriptor, _ ->
            found += descriptor.action.text
            null
        }
        return found
    }

    private fun rangeOf(document: Document, range: TextRange): String {
        fun at(offset: Int) = "${document.getLineNumber(offset) + 1}:${offset - document.getLineStartOffset(document.getLineNumber(offset)) + 1}"
        return "${at(range.startOffset)}-${at(range.endOffset)}"
    }
}

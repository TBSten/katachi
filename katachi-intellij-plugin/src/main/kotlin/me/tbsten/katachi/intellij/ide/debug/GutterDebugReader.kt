package me.tbsten.katachi.intellij.ide.debug

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.LineMarkerSettings
import com.intellij.ide.DataManager
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.impl.DocumentMarkupModel
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditorWithPreview
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import me.tbsten.katachi.intellij.ide.gutter.HighlightingRefresher
import me.tbsten.katachi.intellij.ide.gutter.KatachiDeclarationLineMarkerProvider
import me.tbsten.katachi.intellij.ide.gutter.GutterMenu
import me.tbsten.katachi.intellij.ide.sdkCall
import java.awt.Component
import java.nio.file.Paths

// The katachi gutter icons and menus of a file, and the editor around them, for the debug bridge.
internal class GutterDebugReader(private val project: Project, private val onScreen: (Component) -> Boolean = { it.isShowing }) {
    fun describeGutter(path: String): String {
        val opened = openedFile(path) ?: return "gutter=$path\nopen=false"
        val marks = ApplicationManager.getApplication().runReadAction<List<String>> {
            markersOf(opened.document).map { info ->
                val line = opened.document.getLineNumber(info.startOffset) + 1
                val menu = if (info.navigationHandler is GutterMenu) "menu" else "nomenu"
                "mark=$line|$menu|${info.element?.text.orEmpty().oneLine()}|${tooltipOf(info).oneLine()}"
            }
        }
        return (listOf("gutter=$path", "open=true", "marks=${marks.size}") + marks).joinToString("\n")
    }

    fun clickGutter(path: String, line: Int): String {
        val menu = menuAt(path, line) ?: return "menu=none"
        val lines = mutableListOf<String>()
        onEdt {
            val context = contextOf(path)
            val popup = menu.createPopup(context)
            project.textEditorOf(path)?.let { sdkCall("show the katachi gutter menu") { popup.showInBestPositionFor(it) } }
            lines += "menu=${menu.title()}"
            rowsOf(menu.actionGroup(context), nested = false).forEach { lines += it }
            popup.cancel()
        }
        return lines.joinToString("\n")
    }

    fun screenshotGutterMenu(path: String, line: Int, out: String): String {
        val opened = openedFile(path) ?: return "saved=none"
        val handler = ApplicationManager.getApplication().runReadAction<Any?> {
            markersOf(opened.document).firstOrNull { opened.document.getLineNumber(it.startOffset) + 1 == line }?.navigationHandler
        }
        var result = "saved=none"
        onEdt {
            val popup = when (handler) {
                is GutterMenu -> handler.createPopup(contextOf(path))
                is me.tbsten.katachi.intellij.ide.authoring.gutter.DefinitionGutterMenu -> handler.createPopup(contextOf(path))
                else -> return@onEdt
            }
            project.textEditorOf(path)?.let { sdkCall("show the katachi gutter menu") { popup.showInBestPositionFor(it) } }
            result = DebugScreenshots(project).ofPopup(popup, out)
            popup.cancel()
        }
        return result
    }

    fun chooseFromGutter(path: String, line: Int, row: String): String {
        val menu = menuAt(path, line) ?: return "chosen=none"
        var chosen = "chosen=none"
        onEdt {
            val target = allRows(menu.actionGroup(contextOf(path))).firstOrNull { it.row.text.startsWith(row) && it.row.enabled }
            if (target != null) {
                chosen = "chosen=${target.row.text.oneLine()}"
                target.choose()
            }
        }
        return chosen
    }

    fun describeCaret(): String = onEdtResult {
        sdkCall("read the caret") {
            val editor = FileEditorManager.getInstance(project).selectedTextEditor
            val name = editor?.let { FileDocumentManager.getInstance().getFile(it.document)?.name }
            if (editor == null || name == null) "caret=none" else "caret=$name|${editor.caretModel.logicalPosition.line + 1}"
        }.getOrDefault("caret=none")
    }

    fun chooseFromGutterLater(path: String, line: Int, row: String): String {
        val menu = menuAt(path, line) ?: return "chosen=none"
        var chosen = "chosen=none"
        onEdt {
            val target = allRows(menu.actionGroup(contextOf(path))).firstOrNull { it.row.text.startsWith(row) && it.row.enabled }
            if (target != null) {
                chosen = "chosen=${target.row.text.oneLine()}"
                ApplicationManager.getApplication().invokeLater({ sdkCall("choose ${target.row.text} of the katachi gutter menu") { target.choose() } }, ModalityState.any())
            }
        }
        return chosen
    }

    /**
     * Puts the text editor of [path] on screen where the file is open in an editor with a preview (Markdown): platform 262 and later
     * open README.md preview only, and the daemon draws the gutter of an editor on screen only, so the file is analyzed again after the switch.
     * One `editor=<layout>` line per such editor, after the switch.
     */
    fun showTextEditor(path: String): String {
        val file = LocalFileSystem.getInstance().findFileByNioFile(Paths.get(path)) ?: return "layout=$path\nopen=false"
        val layouts = onEdtResult {
            FileEditorManager.getInstance(project).getEditors(file).filterIsInstance<TextEditorWithPreview>().map { editor ->
                // getLayout and setLayout are functions of the Kotlin class, not a property.
                if (editor.getLayout() == TextEditorWithPreview.Layout.SHOW_PREVIEW) {
                    sdkCall("show the text editor of ${file.path}") { editor.setLayout(TextEditorWithPreview.Layout.SHOW_EDITOR) }
                    // The daemon skipped the text editor while it was hidden, and in prerelease 10-5 did not come back to it once shown.
                    sdkCall("analyze ${file.path} again") {
                        val psiFile = ApplicationManager.getApplication().runReadAction<PsiFile?> { PsiManager.getInstance(project).findFile(file) }
                        if (psiFile != null) {
                            ApplicationManager.getApplication().runReadAction<Unit> {
                                DaemonCodeAnalyzer.getInstance(project).restart(psiFile, "katachi: the debug bridge showed the text editor")
                            }
                        }
                    }
                }
                "editor=${editor.getLayout()?.name}"
            }
        }
        return (listOf("layout=$path", "open=true") + layouts).joinToString("\n")
    }

    fun setGutterIcons(enabled: Boolean): String {
        onEdt {
            sdkCall("switch the katachi gutter icons") { LineMarkerSettings.getSettings().setEnabled(KatachiDeclarationLineMarkerProvider(), enabled) }
            HighlightingRefresher.getInstance(project).redrawNow("the debug bridge switched the gutter icons ${if (enabled) "on" else "off"}")
        }
        return "gutterIcons=$enabled"
    }

    private fun contextOf(path: String): DataContext =
        project.textEditorOf(path)?.let { DataManager.getInstance().getDataContext(it.contentComponent) } ?: DataContext.EMPTY_CONTEXT

    private fun markersOf(document: Document): List<LineMarkerInfo<*>> =
        sdkCall("read the line markers") {
            DocumentMarkupModel.forDocument(document, project, false)?.allHighlighters.orEmpty()
                .mapNotNull { (it.gutterIconRenderer as? LineMarkerInfo.LineMarkerGutterIconRenderer<*>)?.lineMarkerInfo }
        }.getOrDefault(emptyList())
            .filter { it.lineMarkerTooltip?.startsWith("katachi:") == true }
            .sortedBy { it.startOffset }

    private fun tooltipOf(info: LineMarkerInfo<*>): String = info.createGutterRenderer()?.accessibleName ?: info.lineMarkerTooltip.orEmpty()

    private fun menuAt(path: String, line: Int): GutterMenu? {
        val opened = openedFile(path) ?: return null
        return ApplicationManager.getApplication().runReadAction<GutterMenu?> {
            markersOf(opened.document).firstOrNull { opened.document.getLineNumber(it.startOffset) + 1 == line }?.navigationHandler as? GutterMenu
        }
    }

    private fun rowsOf(group: DefaultActionGroup, nested: Boolean): List<String> = group.getChildActionsOrStubs().flatMap { child ->
        val key = if (nested) "subitem" else "item"
        when {
            child is GutterMenu.RowAction -> listOf("$key=${child.row.text.oneLine()}|${child.row.trailing.orEmpty().oneLine()}|${if (child.row.enabled) "enabled" else "disabled"}")
            child is GutterMenu.SubMenu -> listOf("submenu=${child.templatePresentation.text.orEmpty().oneLine()}") + rowsOf(child, nested = true)
            child is Separator && child.text.isNullOrEmpty() -> listOf("separator")
            child is Separator -> listOf("section=${child.text.orEmpty().oneLine()}")
            else -> listOf("other=${child.javaClass.simpleName}")
        }
    }

    private fun allRows(group: DefaultActionGroup): List<GutterMenu.RowAction> = group.getChildActionsOrStubs().flatMap { child: AnAction ->
        when (child) {
            is GutterMenu.RowAction -> listOf(child)
            is DefaultActionGroup -> allRows(child)
            else -> emptyList()
        }
    }
}

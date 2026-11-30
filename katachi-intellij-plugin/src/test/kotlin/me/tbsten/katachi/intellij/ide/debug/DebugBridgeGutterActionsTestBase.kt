package me.tbsten.katachi.intellij.ide.debug

import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.ui.EditorNotificationPanel
import com.intellij.codeInsight.daemon.LineMarkerSettings
import me.tbsten.katachi.intellij.ide.definition.ResolvedSite
import me.tbsten.katachi.intellij.ide.gutter.KatachiDeclarationLineMarkerProvider
import me.tbsten.katachi.intellij.ide.gutter.annotator.AnnotatorTestBase
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.testing.AnnotationFixtures
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.fileDeclarations
import me.tbsten.katachi.intellij.testing.fileRoles
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.roleFileDeclarations
import me.tbsten.katachi.intellij.testing.roleModel

internal abstract class DebugBridgeGutterActionsTestBase : AnnotatorTestBase() {
    internal val service = roleModel("domain.Service", layoutEntry(GutterFixtures.SERVICE_PATH))

    internal val serviceFile = "HealthService.kt"

    internal val servicePath get() = lightPath(serviceFile).toString()

    internal fun <T> withBridge(block: (KatachiDebugBridge) -> T): T {
        val previous = System.getProperty("katachi.debugBridge")
        System.setProperty("katachi.debugBridge", "true")
        try {
            return block(KatachiDebugBridge(project).also { it.onScreen = ::chainVisible })
        } finally {
            if (previous == null) System.clearProperty("katachi.debugBridge") else System.setProperty("katachi.debugBridge", previous)
        }
    }

    /** A headless test has no screen: a part is "on screen" when it and everything above it is visible. */
    internal fun chainVisible(part: java.awt.Component): Boolean = generateSequence(part) { it.parent }.all { it.isVisible }

    override fun setUp() {
        super.setUp()
        useLocalFiles()
    }

    override fun tearDown() {
        try {
            LineMarkerSettings.getSettings().setEnabled(KatachiDeclarationLineMarkerProvider(), true)
        } finally {
            super.tearDown()
        }
    }

    internal fun serviceReady() {
        val explanation = roleFileDeclarations(
            service,
            fileDeclarations(GutterFixtures.SERVICE_PATH, declarationModel(SourceDeclarationKind.Class, "HealthService", 7, rules = listOf(GutterFixtures.SERVICE_RULE))),
        )
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), listOf(explanation))
    }

    internal fun editorOfOpenFile(): FileEditor = FileEditorManager.getInstance(project).getEditors(myFixture.file.virtualFile).first()

    /**
     * Puts a banner over the open editor the way the real editor does, inside the editor's own component (a headless editor has no parent above it): the
     * test editor manager's `addTopComponent` keeps the part to itself and draws it nowhere. That a real IDE draws it there is
     * for the real-IDE test to show.
     */
    internal fun addBanner(text: String, vararg links: String): EditorNotificationPanel {
        val editor = editorOfOpenFile()
        val panel = EditorNotificationPanel(editor, EditorNotificationPanel.Status.Warning).text(text)
        links.forEach { panel.createActionLabel(it) {} }
        editor.component.add(panel)
        return panel
    }

    internal fun annotatedFile() {
        definitions.resolveWith(DeclarationSiteRef("ServiceRole.kt", 94), ResolvedSite.Found(myFixture.addFileToProject("ServiceRole.kt", "// role\n".repeat(100)).virtualFile, 94))
        serviceReady()
        open(serviceFile, "package a\n\ninternal class HealthService\n")
        checkRan(listOf(AnnotationFixtures.unsatisfied(lightPath(serviceFile), "HealthService", line = 3)))
        annotated()
    }
}

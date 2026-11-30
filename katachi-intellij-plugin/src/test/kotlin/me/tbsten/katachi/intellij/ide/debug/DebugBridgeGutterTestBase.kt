package me.tbsten.katachi.intellij.ide.debug

import me.tbsten.katachi.intellij.ide.gutter.GutterMenu
import me.tbsten.katachi.intellij.ide.gutter.RecordingAction
import me.tbsten.katachi.intellij.ide.gutter.annotator.AnnotatorTestBase
import me.tbsten.katachi.intellij.model.RuleRef
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.fileDeclarations
import me.tbsten.katachi.intellij.testing.fileRoles
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.roleFileDeclarations
import me.tbsten.katachi.intellij.testing.roleModel

internal abstract class DebugBridgeGutterTestBase : AnnotatorTestBase() {
    internal val service = roleModel("domain.Service", layoutEntry(GutterFixtures.SERVICE_PATH))

    internal val serviceFile = "HealthService.kt"

    internal val servicePath get() = lightPath(serviceFile).toString()

    internal fun <T> withBridge(block: (KatachiDebugBridge) -> T): T {
        val previous = System.getProperty("katachi.debugBridge")
        System.setProperty("katachi.debugBridge", "true")
        try {
            return block(KatachiDebugBridge(project))
        } finally {
            if (previous == null) System.clearProperty("katachi.debugBridge") else System.setProperty("katachi.debugBridge", previous)
        }
    }

    override fun setUp() {
        super.setUp()
        useLocalFiles()
    }

    internal fun serviceReady(rule: RuleRef = GutterFixtures.SERVICE_RULE) {
        val explanation = roleFileDeclarations(
            service,
            fileDeclarations(GutterFixtures.SERVICE_PATH, declarationModel(SourceDeclarationKind.Class, "HealthService", 7, rules = listOf(rule))),
        )
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), listOf(explanation))
    }

    internal fun withMenuActions() {
        actions[GutterMenu.RUN_CHECK] = RecordingAction("Run the check")
        actions[GutterMenu.REFRESH] = RecordingAction("Refresh")
    }
}

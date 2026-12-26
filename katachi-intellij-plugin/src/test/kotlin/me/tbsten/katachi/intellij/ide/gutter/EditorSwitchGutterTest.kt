package me.tbsten.katachi.intellij.ide.gutter

import me.tbsten.katachi.intellij.ide.KatachiFeature
import me.tbsten.katachi.intellij.ide.withFeatureOff
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.fileRoles

/** The editor switch of the settings in front of the ◆ of a source file. */
internal class EditorSwitchGutterTest : DeclarationLineMarkerTestBase() {
    fun `test エディタを切ると ソースファイルに ◆ は 1 つも出ず 戻すと出る`() {
        val answer = serviceWithMembers(declarationModel(SourceDeclarationKind.Fun, "currentHealth", 10, rules = listOf(functionRule)))
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), answer)

        val off = project.withFeatureOff(KatachiFeature.Editor) { drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT) }
        assertEquals(emptyList<DrawnMark>(), off)

        assertEquals(listOf("HealthService", "healthRepository", "currentHealth"), redrawn().map { it.leaf })
    }

    fun `test 生成やスクリプトのスイッチは ◆ を消さない`() {
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        for (feature in listOf(KatachiFeature.TemplateGeneration, KatachiFeature.Script, KatachiFeature.Mcp)) {
            val marks = project.withFeatureOff(feature) { drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT) }
            assertEquals("$feature", listOf("HealthService"), marks.map { it.leaf })
        }
    }
}

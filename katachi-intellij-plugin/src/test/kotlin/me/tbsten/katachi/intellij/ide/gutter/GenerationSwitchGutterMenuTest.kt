package me.tbsten.katachi.intellij.ide.gutter

import me.tbsten.katachi.intellij.ide.KatachiFeature
import me.tbsten.katachi.intellij.ide.withFeatureOff

/** The generation switch of the settings in front of the menu a ◆ of a source file opens. */
internal class GenerationSwitchGutterMenuTest : GutterMenuTestBase() {
    private val generateRow = "+ New domain.Service from template…"

    fun `test 生成を切ると ◆ のメニューの生成の行だけが押せなくなり 戻すと押せる`() {
        val menu = openMenu()
        val on = menu.shown()
        assertTrue("$on", generateRow in on)

        val off = project.withFeatureOff(KatachiFeature.TemplateGeneration) { menu.shown() }

        assertEquals(on.map { if (it == generateRow) "(disabled) $it" else it }, off)
        assertEquals(on, menu.shown())
    }

    fun `test エディタ以外のスイッチは ◆ のメニューを変えない`() {
        val menu = openMenu()
        val on = menu.shown()
        for (feature in listOf(KatachiFeature.Script, KatachiFeature.Mcp)) {
            assertEquals("$feature", on, project.withFeatureOff(feature) { menu.shown() })
        }
    }
}

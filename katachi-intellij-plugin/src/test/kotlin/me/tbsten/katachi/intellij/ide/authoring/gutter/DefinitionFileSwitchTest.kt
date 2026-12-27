package me.tbsten.katachi.intellij.ide.authoring.gutter

import me.tbsten.katachi.intellij.ide.KatachiFeature
import me.tbsten.katachi.intellij.ide.withFeatureOff

/** The switches of the settings in front of the ◆ of a definition file and its menu. */
internal class DefinitionFileSwitchTest : DefinitionGutterTestSupport() {
    fun `test エディタを切ると 定義ファイルに ◆ は出ず 戻すと出る`() {
        val on = openedMarks().map { it.line }
        assertEquals(listOf(2, 4), on)

        assertEquals(emptyList<Any>(), project.withFeatureOff(KatachiFeature.Editor) { definitionMarks() })

        assertEquals(on, definitionMarks().map { it.line })
    }

    fun `test 生成を切ると 役割の ◆ のメニューの生成の行だけが押せなくなる`() {
        val menu = openedMarks().first().menu
        val on = menu.shown()
        val generate = on.single { it.startsWith("Generate from") }

        val off = project.withFeatureOff(KatachiFeature.TemplateGeneration) { menu.shown() }

        assertEquals(on.map { if (it == generate) "(disabled) $it" else it }, off)
        assertEquals(on, menu.shown())
    }
}

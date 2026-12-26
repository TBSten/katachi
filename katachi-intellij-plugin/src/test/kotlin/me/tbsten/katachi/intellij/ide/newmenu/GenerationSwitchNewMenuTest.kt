package me.tbsten.katachi.intellij.ide.newmenu

import me.tbsten.katachi.intellij.ide.KatachiFeature
import me.tbsten.katachi.intellij.ide.withFeatureOff

/** The generation switch of the settings in front of New › katachi. */
internal class GenerationSwitchNewMenuTest : NewMenuTestSupport() {
    fun `test 生成を切ると New の katachi は出ず 戻すと出る`() {
        installReadyMenu(screen)
        val on = menuOn(directory(example))
        assertEquals(listOf("feature", "  Screen — feature/<feature>/ui/<screen>Screen.kt"), on)

        assertEquals(emptyList<String>(), project.withFeatureOff(KatachiFeature.TemplateGeneration) { menuOn(directory(example)) })

        assertEquals(on, menuOn(directory(example)))
    }

    fun `test エディタを切っても New の katachi は出る`() {
        installReadyMenu(screen)
        assertEquals(1, project.withFeatureOff(KatachiFeature.Editor) { menuOn(directory(example)) }.count { it == "feature" })
    }
}

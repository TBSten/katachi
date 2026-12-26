package me.tbsten.katachi.intellij.ide.authoring.errors

import me.tbsten.katachi.intellij.ide.KatachiFeature
import me.tbsten.katachi.intellij.ide.withFeatureOff

/** The editor switch of the settings in front of the mistakes of a definition: the underline in the file and the banner in the other files. */
internal class EditorSwitchDefinitionErrorTest : DefinitionErrorNotificationTestBase() {
    fun `test エディタを切ると 定義の誤りの下線は付かず 戻すと付く`() {
        openDefinition()
        rejected(mistake(4))

        assertEquals(emptyList<Any>(), project.withFeatureOff(KatachiFeature.Editor) { annotated() })

        assertEquals(listOf(4), annotated().map { it.line })
    }

    fun `test エディタを切ると 定義を読めない通知は出ず 戻すと出る`() {
        openDefinition()
        rejected(mistake(4))
        val (file, editor) = otherSource()

        assertNull(project.withFeatureOff(KatachiFeature.Editor) { panelOf(file, editor) })

        assertNotNull(panelOf(file, editor))
    }
}

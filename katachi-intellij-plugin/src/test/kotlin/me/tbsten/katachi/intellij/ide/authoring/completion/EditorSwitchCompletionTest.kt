package me.tbsten.katachi.intellij.ide.authoring.completion

import me.tbsten.katachi.intellij.ide.KatachiFeature
import me.tbsten.katachi.intellij.ide.withFeatureOff

/** The editor switch of the settings in front of the names offered inside the strings of a definition. */
internal class EditorSwitchCompletionTest : DefinitionCompletionTestBase() {
    private val text = """
        "*Screen.kt".file().template {
            captureValue("<caret>")
        }
    """

    fun `test エディタを切ると capture の名前は候補に出ない`() {
        open(text)
        assertEquals(emptyList<String>(), project.withFeatureOff(KatachiFeature.Editor) { offered() })
    }

    fun `test 生成を切っても capture の名前は候補に出る`() {
        open(text)
        assertEquals(listOf("feature", "name", "nameOf"), project.withFeatureOff(KatachiFeature.TemplateGeneration) { offered() })
    }
}

package me.tbsten.katachi.intellij.ide.gutter.annotator

import me.tbsten.katachi.intellij.ide.KatachiFeature
import me.tbsten.katachi.intellij.ide.withFeatureOff
import me.tbsten.katachi.intellij.testing.AnnotationFixtures

/** The editor switch of the settings in front of the underline of a violation. */
internal class EditorSwitchViolationTest : ViolationAnnotatorTestBase() {
    fun `test エディタを切ると 違反の下線は付かず 戻すと付く`() {
        openSource()
        checkRan(listOf(AnnotationFixtures.unsatisfied(path, "HealthService", line = 3)))

        assertEquals(emptyList<Any>(), project.withFeatureOff(KatachiFeature.Editor) { annotated() })

        assertEquals(listOf("HealthService"), annotated().map { it.text })
    }
}

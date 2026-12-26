package me.tbsten.katachi.intellij.ide

import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.testFramework.TestActionEvent
import com.intellij.util.xmlb.XmlSerializer
import me.tbsten.katachi.intellij.AnalysisTestBase
import me.tbsten.katachi.intellij.ide.notification.entrySettingsOf
import me.tbsten.katachi.intellij.ide.rules.ruleSettingsOf

/** The four switches of Settings | Tools | katachi: what they are by default, how they are kept, and what reads them. */
internal class KatachiFeatureTest : AnalysisTestBase() {

    fun `test 機能のスイッチは 4 つとも既定で入っている`() {
        val settings = KatachiSettings()
        assertEquals(KatachiFeature.entries.associateWith { true }, KatachiFeature.entries.associateWith(settings::isOn))
        assertEquals(KatachiFeature.entries.associateWith { true }, KatachiFeature.entries.associateWith { it.isOn(project) })
    }

    fun `test 切ったスイッチだけが切れ 保存して読み戻せる`() {
        for (feature in KatachiFeature.entries) {
            val written = KatachiSettings().apply { turn(feature, on = false) }
            val read = KatachiSettings()
            read.loadState(XmlSerializer.deserialize(XmlSerializer.serialize(written.state), KatachiSettingsState::class.java))
            assertEquals("$feature", KatachiFeature.entries.associateWith { it != feature }, KatachiFeature.entries.associateWith(read::isOn))
        }
    }

    fun `test スイッチの無い版が書いた設定を読むと 4 つとも入っている`() {
        val old = KatachiSettingsState().apply { autoReloadOnSave = false }
        val read = KatachiSettings()
        read.loadState(XmlSerializer.deserialize(XmlSerializer.serialize(old), KatachiSettingsState::class.java))
        assertFalse(read.autoReloadOnSave)
        assertTrue(KatachiFeature.entries.all(read::isOn))
    }

    fun `test プロジェクトの設定で切ると そのプロジェクトで切れていると答える`() {
        for (feature in KatachiFeature.entries) {
            project.withFeatureOff(feature) {
                assertEquals("$feature", KatachiFeature.entries.associateWith { it != feature }, KatachiFeature.entries.associateWith { it.isOn(project) })
            }
        }
    }

    fun `test テンプレートの通知はエディタと生成の両方が入っているときだけ出て 個別の設定は変わらない`() {
        val settings = KatachiSettings()
        assertTrue(entrySettingsOf(settings).notificationsEnabled)

        settings.editorEnabled = false
        assertFalse(entrySettingsOf(settings).notificationsEnabled)
        settings.editorEnabled = true
        settings.templateGenerationEnabled = false
        assertFalse(entrySettingsOf(settings).notificationsEnabled)

        assertTrue("the user's own choices are kept", settings.editorNotificationEnabled && settings.notifyOnEmptyFile && settings.notifyOnFileWithContent)
        assertTrue("loading does not follow the switches", entrySettingsOf(settings).loadWithoutUser)
    }

    fun `test Role に入らないファイルの通知はエディタを切ると出ず 生成を切っても出る`() {
        val settings = KatachiSettings()
        settings.templateGenerationEnabled = false
        assertTrue(ruleSettingsOf(settings).notificationsEnabled)

        settings.editorEnabled = false
        assertFalse(ruleSettingsOf(settings).notificationsEnabled)
        assertTrue(ruleSettingsOf(settings).notifyOnNoRole)
    }

    fun `test 生成を切ると Generate from Template のアクションが消え 戻すと出る`() {
        val action = GenerateFromTemplateAction()
        fun visible(): Boolean {
            val event = TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project))
            action.update(event)
            return event.presentation.isEnabledAndVisible
        }
        assertTrue(visible())
        project.withFeatureOff(KatachiFeature.TemplateGeneration) { assertFalse(visible()) }
        project.withFeatureOff(KatachiFeature.Editor) { assertTrue("another switch does not hide it", visible()) }
        assertTrue(visible())
    }

    fun `test 生成を切ると ツールウィンドウは出ない`() {
        val factory = KatachiToolWindowFactory()
        assertTrue(factory.shouldBeAvailable(project))
        project.withFeatureOff(KatachiFeature.TemplateGeneration) { assertFalse(factory.shouldBeAvailable(project)) }
    }
}

package me.tbsten.katachi.intellij.ide.notification

import com.intellij.openapi.util.text.StringUtil
import com.intellij.testFramework.DumbModeTestUtils
import me.tbsten.katachi.intellij.ide.KatachiBundle
import me.tbsten.katachi.intellij.testing.MISNAMED
import me.tbsten.katachi.intellij.testing.STRAY
import me.tbsten.katachi.intellij.testing.USE_CASE_DIRECTORY

/** When the no-role notification is shown and when it is held back. */
internal class NoRoleNotificationConditionsTest : NoRoleNotificationTestBase() {
    fun `test 設定の当たる Role が無いファイルの通知か通知の全体が off なら出ない`() {
        fake.emit(ready())
        val file = write(STRAY, "")
        answer(STRAY)
        val editor = open(file)
        assertNotNull(noRolePanelOf(editor))

        settings.notifyOnNoRole = false
        updateAll()
        assertNull("notifyOnNoRole off", noRolePanelOf(editor))

        settings.notifyOnNoRole = true
        updateAll()
        assertNotNull("on again", noRolePanelOf(editor))

        settings.editorNotificationEnabled = false
        updateAll()
        assertNull("all notifications off", noRolePanelOf(editor))
        settings.editorNotificationEnabled = true
    }

    fun `test 知られていないディレクトリの下のファイルは文言に付く説明にそのディレクトリが入り普通の Unexpected には付かない`() {
        fake.emit(ready())
        declareSites()
        val strayEditor = openAnswered(STRAY)
        val plainEditor = openAnswered(MISNAMED)

        val tooltip = labelTooltips(noRolePanelOf(strayEditor) ?: throw AssertionError("no panel"))
        val plain = labelTooltips(noRolePanelOf(plainEditor) ?: throw AssertionError("no panel"))

        val expected = KatachiBundle.message("notification.rules.noRole.unexpectedUnder", "$USE_CASE_DIRECTORY/helpers")
        assertEquals(listOf("<html>${StringUtil.escapeXmlEntities(expected)}</html>"), tooltip.distinct())
        assertEquals("an ordinary Unexpected file has no such tooltip", emptyList<String>(), plain.filterNotNull())
    }

    fun `test dumb mode の間も通知が出る`() {
        fake.emit(ready())
        val file = write(STRAY, "")
        answer(STRAY)

        DumbModeTestUtils.runInDumbModeSynchronously(project) {
            assertNotNull(noRolePanelOf(open(file)))
        }
    }

    fun `test katachi の無いプロジェクトでは出さずサービスも作らない`() {
        definitions = null
        val editor = open(STRAY, "")

        assertNull(noRolePanelOf(editor))
        assertEquals(0, servicesCreated.get())
    }

    fun `test 定義サービスが例外を投げても通知が出ないだけで IDE のエラーにしない`() {
        definitions = ThrowingDefinitions(fake)
        val editor = open(STRAY, "")

        assertNull(noRolePanelOf(editor))
    }

    fun `test 判定は EDT の外で行われ定義サービスへの問い合わせは UI スレッドを使わない`() {
        val recording = RecordingDefinitions(fake)
        fake.emit(ready())
        declareSites()
        answer(STRAY)
        definitions = recording

        val editor = open(STRAY, "")
        assertNotNull(noRolePanelOf(editor))

        assertTrue("asked", recording.threads.isNotEmpty())
        assertFalse("on the EDT: ${recording.threads}", recording.threads.any { it })
    }
}

package me.tbsten.katachi.intellij.ide.debug

import me.tbsten.katachi.intellij.ide.gutter.GutterMenu
import me.tbsten.katachi.intellij.ide.gutter.RecordingAction
import me.tbsten.katachi.intellij.testing.GutterFixtures

/** chooseFromGutter, and the gutter while the debug entry is disabled. */
internal class DebugBridgeGutterChooseTest : DebugBridgeGutterTestBase() {
    // covers: 論点17
    fun `test chooseFromGutter は 行の先頭の文字で選び 押せない行や無い行は none`() {
        val refresh = RecordingAction("Refresh")
        actions[GutterMenu.RUN_CHECK] = RecordingAction("Run the check")
        actions[GutterMenu.REFRESH] = refresh
        serviceReady()
        drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)

        assertEquals("chosen=⟳ Reload Definition", withBridge { it.chooseFromGutter(servicePath, 7, "⟳ Reload") })
        assertEquals(1, refresh.events.size)
        assertEquals("the file and the project reach the action as a click would give them", servicePath, refresh.events.single().dataContext.let {
            com.intellij.openapi.actionSystem.CommonDataKeys.VIRTUAL_FILE.getData(it)?.path
        })

        assertEquals("a row that cannot be chosen is not chosen", "chosen=none", withBridge { it.chooseFromGutter(servicePath, 7, "◆ Allowed by") })
        assertEquals("chosen=none", withBridge { it.chooseFromGutter(servicePath, 7, "no such row") })
        assertEquals("chosen=none", withBridge { it.chooseFromGutter(servicePath, 2, "⟳") })
        assertEquals(1, refresh.events.size)
    }

    // covers: 論点17
    fun `test デバッグ用の入口が無効なときは ◆ も下線も読めない`() {
        val bridge = KatachiDebugBridge(project)
        assertThrows(IllegalStateException::class.java) { bridge.describeGutter(servicePath) }
        assertThrows(IllegalStateException::class.java) { bridge.describeHighlights(servicePath) }
        assertThrows(IllegalStateException::class.java) { bridge.clickGutter(servicePath, 1) }
        assertThrows(IllegalStateException::class.java) { bridge.chooseFromGutter(servicePath, 1, "x") }
    }
}

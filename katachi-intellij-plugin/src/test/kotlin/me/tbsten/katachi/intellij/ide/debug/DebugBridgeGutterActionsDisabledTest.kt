package me.tbsten.katachi.intellij.ide.debug

/** New gutter actions stay hidden while the debug entry is disabled. */
internal class DebugBridgeGutterActionsDisabledTest : DebugBridgeGutterActionsTestBase() {
    fun `test 新しい口は デバッグ用の入口が無効なときは動かない`() {
        val bridge = KatachiDebugBridge(project)
        assertThrows(IllegalStateException::class.java) { bridge.describeBanners(servicePath) }
        assertThrows(IllegalStateException::class.java) { bridge.applyFix(servicePath, 1, "x") }
        assertThrows(IllegalStateException::class.java) { bridge.chooseFromGutterLater(servicePath, 1, "x") }
        assertThrows(IllegalStateException::class.java) { bridge.fillDialog("name", "x") }
        assertThrows(IllegalStateException::class.java) { bridge.pressDialog("generate") }
        assertThrows(IllegalStateException::class.java) { bridge.setGutterIcons(false) }
        assertThrows(IllegalStateException::class.java) { bridge.describeRedraw() }
    }
}

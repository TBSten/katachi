package me.tbsten.katachi.intellij.ide

import com.intellij.testFramework.PlatformTestUtil
import me.tbsten.katachi.intellij.ide.gutter.HighlightingRefresher
import java.nio.file.Path

/** Applying and resetting each setting on the settings page. */
internal class KatachiConfigurableApplyTest : KatachiConfigurableTestBase() {
    // covers: 論点14
    fun `test 変更を適用すると設定に書かれ、元に戻すと画面も戻る`() {
        val settings = KatachiSettings.getInstance(project)
        try {
            enabledBox.doClick()
            autoLoadBox.doClick()
            assertTrue(configurable.isModified)

            configurable.apply()

            assertFalse(settings.editorNotificationEnabled)
            assertFalse(settings.autoLoadTemplates)
            assertTrue(settings.notifyOnEmptyFile)
            assertFalse(configurable.isModified)

            configurable.reset()
            assertFalse(enabledBox.isSelected)
        } finally {
            settings.editorNotificationEnabled = true
            settings.autoLoadTemplates = true
        }
    }

    fun `test 違反を表示するチェックボックスが 1 つ見え 既定で選ばれている`() {
        val box = box("settings.showViolations")
        assertTrue(box.isSelected)
        assertTrue(box.isEnabled)
    }

    fun `test 違反の表示を替えて適用すると 開いているファイルの描き直しを頼み 関係ない設定だけなら頼まない`() {
        val settings = KatachiSettings.getInstance(project)
        val refresher = HighlightingRefresher.getInstance(project)
        val before = refresher.restarter
        val redraws = mutableListOf<Pair<String, List<Path>>>()
        refresher.restarter = { reason, roots -> redraws += reason to roots }
        try {
            autoLoadBox.doClick()
            configurable.apply()
            // A negative stays a window: a draw that never comes cannot be waited for.
            val window = System.currentTimeMillis() + HighlightingRefresher.SETTLE_MILLIS + 200
            PlatformTestUtil.waitWithEventsDispatching("a window for a draw that must not come", { System.currentTimeMillis() > window && !refresher.isBusy }, 10)
            assertEquals("a setting the annotations do not read draws nothing", emptyList<Pair<String, List<Path>>>(), redraws)

            box("settings.showViolations").doClick()
            configurable.apply()
            // redrawNow draws on its own coroutine: wait for the refresher's record, not for a time.
            PlatformTestUtil.waitWithEventsDispatching("the draw of the setting reached the restarter", { redraws.isNotEmpty() && !refresher.isBusy }, 10)

            assertFalse(settings.showViolationsInEditor)
            assertEquals("every open file is drawn again", 1, redraws.size)
            assertEquals("no root: any open file may hold an annotation", emptyList<Path>(), redraws.single().second)
        } finally {
            refresher.restarter = before
            settings.showViolationsInEditor = true
            settings.autoLoadTemplates = true
        }
    }

    fun `test MCP の生成の許可は既定でオフで 入れて適用すると設定に書かれる`() {
        val settings = KatachiSettings.getInstance(project)
        val box = box("settings.mcpAllowGenerate")
        try {
            assertFalse(box.isSelected)
            assertFalse(settings.mcpAllowGenerate)

            box.doClick()
            assertTrue(configurable.isModified)
            configurable.apply()

            assertTrue(settings.mcpAllowGenerate)
            configurable.reset()
            assertTrue(box.isSelected)
        } finally {
            settings.mcpAllowGenerate = false
        }
    }
}

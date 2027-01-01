package me.tbsten.katachi.intellij.ide

import com.intellij.testFramework.PlatformTestUtil
import com.intellij.ui.TitledSeparator
import com.intellij.util.ui.UIUtil
import me.tbsten.katachi.intellij.AnalysisTestBase
import me.tbsten.katachi.intellij.ide.gutter.HighlightingRefresher
import java.nio.file.Path

/** The switch at the head of each group of the settings page: what it greys out, and what Apply writes. */
internal class KatachiConfigurableFeatureTest : KatachiConfigurableTestBase() {
    private val settings get() = KatachiSettings.getInstance(project)

    override fun tearDown() {
        try {
            settings.templateGenerationEnabled = true
            settings.editorEnabled = true
            settings.scriptEnabled = true
            settings.mcpEnabled = true
        } finally {
            super.tearDown()
        }
    }

    fun `test 機能のスイッチは 4 つとも既定で入っていて その下の項目も選べる`() {
        listOf(generationBox, editorBox, scriptBox, mcpBox).forEach {
            assertTrue("${it.text} selected", it.isSelected)
            assertTrue("${it.text} enabled", it.isEnabled)
        }
        assertTrue(radios.all { it.isEnabled })
        assertTrue(violationsBox.isEnabled)
        assertTrue(allowGenerateBox.isEnabled)
    }

    fun `test テンプレート生成を切ると 生成後に開くファイルの選択肢が選べなくなり 戻すと選べる`() {
        generationBox.doClick()
        assertEquals(listOf(false, false, false), radios.map { it.isEnabled })
        assertTrue("the other groups stay", violationsBox.isEnabled && allowGenerateBox.isEnabled)

        generationBox.doClick()
        assertEquals(listOf(true, true, true), radios.map { it.isEnabled })
    }

    fun `test エディタを切ると ソースファイルの項目がぜんぶ選べなくなり 共通の項目は選べるまま`() {
        editorBox.doClick()

        listOf(violationsBox, enabledBox, emptyBox, contentBox, onceBox, noRoleBox).forEach { assertFalse(it.text, it.isEnabled) }
        assertTrue(autoLoadBox.isEnabled)
        assertTrue(radios.all { it.isEnabled })

        editorBox.doClick()
        listOf(violationsBox, enabledBox, emptyBox, contentBox, onceBox, noRoleBox).forEach { assertTrue(it.text, it.isEnabled) }
    }

    fun `test エディタを戻しても 通知の親が切れている項目は選べないまま`() {
        enabledBox.doClick()
        editorBox.doClick()
        editorBox.doClick()

        assertTrue(enabledBox.isEnabled)
        assertTrue(violationsBox.isEnabled)
        listOf(emptyBox, contentBox, onceBox, noRoleBox).forEach { assertFalse(it.text, it.isEnabled) }
    }

    fun `test MCP を切ると 生成の許可が選べなくなる`() {
        mcpBox.doClick()
        assertFalse(allowGenerateBox.isEnabled)
        mcpBox.doClick()
        assertTrue(allowGenerateBox.isEnabled)
    }

    fun `test スイッチを切って適用すると 4 つとも設定に書かれ 元に戻すと画面も戻る`() {
        listOf(generationBox, editorBox, scriptBox, mcpBox).forEach { it.doClick() }
        assertTrue(configurable.isModified)

        configurable.apply()

        assertEquals(
            KatachiFeature.entries.associateWith { false },
            KatachiFeature.entries.associateWith { it.isOn(project) },
        )
        assertFalse(configurable.isModified)
        configurable.reset()
        listOf(generationBox, editorBox, scriptBox, mcpBox).forEach { assertFalse(it.text, it.isSelected) }
        assertTrue("a switch turned off does not change what is under it", settings.showViolationsInEditor && settings.editorNotificationEnabled)
    }

    fun `test エディタのスイッチを替えて適用すると 開いているファイルの描き直しを頼む`() {
        val refresher = HighlightingRefresher.getInstance(project)
        val before = refresher.restarter
        val redraws = mutableListOf<Pair<String, List<Path>>>()
        refresher.restarter = { reason, roots -> redraws += reason to roots }
        try {
            editorBox.doClick()
            configurable.apply()
            // redrawNow draws on its own coroutine: wait for the refresher's record, not for a time.
            PlatformTestUtil.waitWithEventsDispatching("the draw of the switch reached the restarter", { redraws.isNotEmpty() && !refresher.isBusy }, 10)

            assertEquals("every open file is drawn again", listOf(emptyList<Path>()), redraws.map { it.second })
        } finally {
            refresher.restarter = before
        }
    }
}

/** The page as the platform builds it, with its own question to the IDE: the test IDE bundles the MCP Server. */
internal class KatachiConfigurableDefaultMcpTest : AnalysisTestBase() {
    fun `test MCP Server が入っている IDE では プラットフォームが作る設定画面に MCP の組が出る`() {
        val configurable = KatachiConfigurable(project)
        try {
            val titles = UIUtil.findComponentsOfType(configurable.createComponent(), TitledSeparator::class.java).map { it.text }
            assertTrue("$titles", KatachiBundle.message("settings.group.mcp") in titles)
        } finally {
            configurable.disposeUIResources()
        }
    }
}

/** An IDE without the MCP Server (Android Studio): the tools are never read there, so the page has no group for them. */
internal class KatachiConfigurableWithoutMcpTest : KatachiConfigurableTestBase() {
    override val mcpServerLoaded: Boolean = false

    fun `test MCP Server が無い IDE では MCP の見出しもその項目も出ず 残りは同じ順に並ぶ`() {
        val titles = UIUtil.findComponentsOfType(panel, TitledSeparator::class.java).map { it.text }
        assertEquals(
            listOf(
                "settings.group.generation",
                "settings.group.editor",
                "settings.group.editor.source",
                "settings.group.editor.definition",
                "settings.group.script",
                "settings.group.definition",
            ).map(KatachiBundle::message),
            titles,
        )
        val texts = flatten(panel)
        listOf("settings.feature.mcp", "settings.mcpAllowGenerate").forEach { key ->
            assertFalse(key, texts.contains("[x] ${KatachiBundle.message(key)}"))
        }
    }

    fun `test MCP の項目が無くても 他の項目の適用はできる`() {
        val settings = KatachiSettings.getInstance(project)
        try {
            scriptBox.doClick()
            configurable.apply()
            assertFalse(settings.scriptEnabled)
            assertTrue("what the page does not show is left as it was", settings.mcpEnabled)
        } finally {
            settings.scriptEnabled = true
        }
    }
}

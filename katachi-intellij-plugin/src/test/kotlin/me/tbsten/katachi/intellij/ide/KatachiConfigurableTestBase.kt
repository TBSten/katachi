package me.tbsten.katachi.intellij.ide

import com.intellij.ui.TitledSeparator
import com.intellij.ui.components.JBCheckBox
import com.intellij.util.ui.UIUtil
import me.tbsten.katachi.intellij.AnalysisTestBase
import javax.swing.JComponent
import javax.swing.JRadioButton

internal abstract class KatachiConfigurableTestBase : AnalysisTestBase() {
    internal lateinit var configurable: KatachiConfigurable

    internal lateinit var panel: JComponent

    /** Not the test IDE's own answer: the page must be the same wherever the tests run. */
    internal open val mcpServerLoaded: Boolean = true

    override fun setUp() {
        super.setUp()
        configurable = KatachiConfigurable(project) { mcpServerLoaded }
        panel = configurable.createComponent()
        configurable.reset()
    }

    override fun tearDown() {
        try {
            configurable.disposeUIResources()
        } finally {
            super.tearDown()
        }
    }

    internal fun box(key: String): JBCheckBox {
        val text = KatachiBundle.message(key)
        return UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).single { it.text == text }
    }

    internal val enabledBox get() = box("settings.editorNotification.enabled")

    internal val emptyBox get() = box("settings.editorNotification.empty")

    internal val contentBox get() = box("settings.editorNotification.content")

    internal val onceBox get() = box("settings.editorNotification.contentOnce")

    internal val autoLoadBox get() = box("settings.editorNotification.autoLoad")

    internal val noRoleBox get() = box("settings.rules.noRole")

    internal val generationBox get() = box("settings.feature.templateGeneration")

    internal val editorBox get() = box("settings.feature.editor")

    internal val scriptBox get() = box("settings.feature.script")

    internal val mcpBox get() = box("settings.feature.mcp")

    internal val violationsBox get() = box("settings.showViolations")

    internal val allowGenerateBox get() = box("settings.mcpAllowGenerate")

    internal val radios: List<JRadioButton> get() = UIUtil.findComponentsOfType(panel, JRadioButton::class.java)

    /** The page's parts in tree order: a heading by its title, a checkbox or radio by its text. */
    internal fun flatten(c: java.awt.Component): List<String> = buildList {
        when (c) {
            is TitledSeparator -> add("# ${c.text}")
            is JBCheckBox -> add("[x] ${c.text}")
            is JRadioButton -> add("(o) ${c.text}")
        }
        if (c is java.awt.Container) c.components.forEach { addAll(flatten(it)) }
    }
}

package me.tbsten.katachi.intellij.ide

import com.intellij.ide.DataManager
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.extensions.PluginId
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.options.ex.Settings
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogPanel
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.EditorNotifications
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.panel
import me.tbsten.katachi.intellij.ide.gutter.HighlightingRefresher
import me.tbsten.katachi.intellij.ide.script.KatachiScriptService
import java.awt.Component

internal fun interface SettingsPageOpener {
    fun open(project: Project, source: Component?, pageId: String)
}

internal object DefaultSettingsPageOpener : SettingsPageOpener {
    override fun open(project: Project, source: Component?, pageId: String) {
        val settings: Settings? = source?.let { Settings.KEY.getData(DataManager.getInstance().getDataContext(it)) }
        val target = settings?.find(pageId)
        if (settings != null && target != null) {
            settings.select(target)
        } else {
            ShowSettingsUtil.getInstance().showSettingsDialog(
                project,
                { it is SearchableConfigurable && it.id == pageId },
                null,
            )
        }
    }
}

internal class KatachiConfigurable(
    private val project: Project,
    private val mcpServerLoaded: () -> Boolean,
) : BoundConfigurable(KatachiBundle.message("settings.displayName")) {
    @Suppress("unused") // Called by the platform.
    constructor(project: Project) : this(project, ::isMcpServerLoaded)

    internal var pageOpener: SettingsPageOpener = DefaultSettingsPageOpener

    override fun createPanel(): DialogPanel = sdkCall("build the katachi settings page") {
        val settings = KatachiSettings.getInstance(project)
        panel {
            group(KatachiBundle.message("settings.group.generation")) { generationRows(settings) }
            group(KatachiBundle.message("settings.group.editor")) {
                editorRows(settings) { source -> pageOpener.open(project, source, GUTTER_ICONS_ID) }
            }
            group(KatachiBundle.message("settings.group.script")) {
                row {
                    checkBox(KatachiBundle.message("settings.feature.script"))
                        .bindSelected(settings::scriptEnabled)
                        .comment(KatachiBundle.message("settings.feature.script.comment"))
                }
            }
            // An IDE without the MCP Server never reads the tools, so their switches would change nothing there.
            if (sdkCall("ask whether the MCP Server is loaded") { mcpServerLoaded() }.getOrDefault(false)) {
                group(KatachiBundle.message("settings.group.mcp")) { mcpRows(settings) }
            }
            group(KatachiBundle.message("settings.group.definition")) {
                row {
                    checkBox(KatachiBundle.message("settings.editorNotification.autoLoad"))
                        .bindSelected(settings::autoLoadTemplates)
                }
                row {
                    checkBox(KatachiBundle.message("settings.autoReload"))
                        .bindSelected(settings::autoReloadOnSave)
                        .comment(KatachiBundle.message("settings.autoReload.comment"))
                }
            }
        }
    }.getOrElse { DialogPanel() }

    override fun apply() {
        val settings = KatachiSettings.getInstance(project)
        val before = Applied.of(settings)
        super.apply()
        val after = Applied.of(settings)
        sdkCall("update the editor notifications") { EditorNotifications.getInstance(project).updateAllNotifications() }
        // The daemon is asked only when it runs again: an unchanged file would keep (or lack) the ◆, the underlines and the Code Vision.
        if (before.showViolations != after.showViolations || before.editor != after.editor) {
            HighlightingRefresher.getInstance(project).redrawNow("the setting of what katachi shows in the editor changed")
        }
        if (before.generation != after.generation) {
            sdkCall("show or hide the katachi tool window") {
                ToolWindowManager.getInstance(project).getToolWindow(KatachiToolWindowFactory.TOOL_WINDOW_ID)?.isAvailable = after.generation
            }
        }
        if (before.script != after.script) {
            sdkCall("follow the script switch") { KatachiScriptService.getInstance().switched(project) }
        }
    }

    private data class Applied(val showViolations: Boolean, val editor: Boolean, val generation: Boolean, val script: Boolean) {
        companion object {
            fun of(settings: KatachiSettings) = Applied(
                showViolations = settings.showViolationsInEditor,
                editor = settings.isOn(KatachiFeature.Editor),
                generation = settings.isOn(KatachiFeature.TemplateGeneration),
                script = settings.isOn(KatachiFeature.Script),
            )
        }
    }

    companion object {
        const val ID: String = "me.tbsten.katachi.intellij.settings"

        internal const val GUTTER_ICONS_ID: String = "editor.preferences.gutterIcons"

        internal const val MCP_SERVER_PLUGIN_ID: String = "com.intellij.mcpServer"

        // Not PluginManagerCore.getPlugin: it is internal API since 262.
        // TODO(262): PluginDetailsService.isLoaded, its public replacement, once sinceBuild is 262 or later (261 does not have it).
        private fun isMcpServerLoaded(): Boolean = PluginManagerCore.isLoaded(PluginId.getId(MCP_SERVER_PLUGIN_ID))
    }
}

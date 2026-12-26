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
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.dsl.builder.Cell
import com.intellij.ui.dsl.builder.Panel
import com.intellij.ui.dsl.builder.bind
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.builder.selected
import com.intellij.ui.layout.and
import me.tbsten.katachi.intellij.data.generate.OpenAfterGeneration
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
            group(KatachiBundle.message("settings.group.editor")) { editorRows(settings) }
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

    private fun Panel.generationRows(settings: KatachiSettings) {
        lateinit var feature: Cell<JBCheckBox>
        row {
            feature = checkBox(KatachiBundle.message("settings.feature.templateGeneration"))
                .bindSelected(settings::templateGenerationEnabled)
                .comment(KatachiBundle.message("settings.feature.templateGeneration.comment"))
        }
        indent {
            buttonsGroup(KatachiBundle.message("settings.openAfter")) {
                row { radioButton(KatachiBundle.message("settings.open.first"), OpenAfterGeneration.First) }
                row { radioButton(KatachiBundle.message("settings.open.all"), OpenAfterGeneration.All) }
                row { radioButton(KatachiBundle.message("settings.open.none"), OpenAfterGeneration.None) }
            }.bind(settings::openAfterGeneration)
        }.enabledIf(feature.selected)
    }

    private fun Panel.editorRows(settings: KatachiSettings) {
        lateinit var feature: Cell<JBCheckBox>
        row {
            feature = checkBox(KatachiBundle.message("settings.feature.editor"))
                .bindSelected(settings::editorEnabled)
                .comment(KatachiBundle.message("settings.feature.editor.comment"))
        }
        indent {
            group(KatachiBundle.message("settings.group.editor.source")) { sourceFileRows(settings) }
            group(KatachiBundle.message("settings.group.editor.definition")) {
                row { comment(KatachiBundle.message("settings.editor.definition.comment")) }
            }
        }.enabledIf(feature.selected)
    }

    private fun Panel.sourceFileRows(settings: KatachiSettings) {
        row {
            checkBox(KatachiBundle.message("settings.showViolations")).bindSelected(settings::showViolationsInEditor)
        }
        lateinit var enabled: Cell<JBCheckBox>
        lateinit var withContent: Cell<JBCheckBox>
        row {
            enabled = checkBox(KatachiBundle.message("settings.editorNotification.enabled"))
                .bindSelected(settings::editorNotificationEnabled)
        }
        indent {
            row {
                checkBox(KatachiBundle.message("settings.editorNotification.empty"))
                    .bindSelected(settings::notifyOnEmptyFile)
                    .enabledIf(enabled.selected)
            }
            row {
                withContent = checkBox(KatachiBundle.message("settings.editorNotification.content"))
                    .bindSelected(settings::notifyOnFileWithContent)
                    .enabledIf(enabled.selected)
            }
            indent {
                row {
                    checkBox(KatachiBundle.message("settings.editorNotification.contentOnce"))
                        .bindSelected(settings::notifyOnContentOnce)
                        .enabledIf(enabled.selected and withContent.selected)
                }
            }
            row {
                checkBox(KatachiBundle.message("settings.rules.noRole"))
                    .bindSelected(settings::notifyOnNoRole)
                    .enabledIf(enabled.selected)
            }
        }
        row {
            // The link opens the IDE's own page; when it cannot, the sentence still tells where to go.
            comment(KatachiBundle.message("settings.gutterIcons.comment")) { event ->
                sdkCall("open the Gutter Icons settings") {
                    pageOpener.open(project, event.source as? Component, GUTTER_ICONS_ID)
                }
            }
        }
    }

    private fun Panel.mcpRows(settings: KatachiSettings) {
        lateinit var feature: Cell<JBCheckBox>
        row {
            feature = checkBox(KatachiBundle.message("settings.feature.mcp"))
                .bindSelected(settings::mcpEnabled)
                .comment(KatachiBundle.message("settings.feature.mcp.comment"))
        }
        indent {
            row {
                checkBox(KatachiBundle.message("settings.mcpAllowGenerate"))
                    .bindSelected(settings::mcpAllowGenerate)
                    .comment(KatachiBundle.message("settings.mcpAllowGenerate.comment"))
            }
        }.enabledIf(feature.selected)
    }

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

        private fun isMcpServerLoaded(): Boolean {
            val id = PluginId.getId(MCP_SERVER_PLUGIN_ID)
            return PluginManagerCore.getPlugin(id) != null && !PluginManagerCore.isDisabled(id)
        }
    }
}

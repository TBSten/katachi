package me.tbsten.katachi.intellij.ide

import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.dsl.builder.Cell
import com.intellij.ui.dsl.builder.Panel
import com.intellij.ui.dsl.builder.bind
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.selected
import com.intellij.ui.layout.and
import me.tbsten.katachi.intellij.data.generate.OpenAfterGeneration
import java.awt.Component

// The rows of the groups of Settings | Tools | katachi that a feature's switch leads: the switch first, what it greys out indented under it.

internal fun Panel.generationRows(settings: KatachiSettings) {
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

internal fun Panel.editorRows(settings: KatachiSettings, openGutterIcons: (Component?) -> Unit) {
    lateinit var feature: Cell<JBCheckBox>
    row {
        feature = checkBox(KatachiBundle.message("settings.feature.editor"))
            .bindSelected(settings::editorEnabled)
            .comment(KatachiBundle.message("settings.feature.editor.comment"))
    }
    indent {
        group(KatachiBundle.message("settings.group.editor.source")) { sourceFileRows(settings, openGutterIcons) }
        group(KatachiBundle.message("settings.group.editor.definition")) {
            row { comment(KatachiBundle.message("settings.editor.definition.comment")) }
        }
    }.enabledIf(feature.selected)
}

private fun Panel.sourceFileRows(settings: KatachiSettings, openGutterIcons: (Component?) -> Unit) {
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
            sdkCall("open the Gutter Icons settings") { openGutterIcons(event.source as? Component) }
        }
    }
}

internal fun Panel.mcpRows(settings: KatachiSettings) {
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

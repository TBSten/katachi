package me.tbsten.katachi.intellij.ide

import com.intellij.openapi.project.Project

/** A part of the plugin that Settings | Tools | katachi turns on and off as a whole. */
internal enum class KatachiFeature {
    TemplateGeneration,
    Editor,
    Script,
    Mcp,
    ;

    /** On when the setting cannot be read: an unreadable setting must not take a feature away. */
    fun isOn(project: Project): Boolean =
        sdkCall("read whether $name is turned on") { KatachiSettings.getInstance(project).isOn(this) }.getOrDefault(true)
}

package me.tbsten.katachi.intellij.ide

import com.intellij.openapi.project.Project

/** Runs [block] with [feature] turned off and turns it on again whatever happens: the light project outlives the test. */
internal fun <T> Project.withFeatureOff(feature: KatachiFeature, block: () -> T): T {
    val settings = KatachiSettings.getInstance(this)
    settings.turn(feature, on = false)
    try {
        return block()
    } finally {
        settings.turn(feature, on = true)
    }
}

internal fun KatachiSettings.turn(feature: KatachiFeature, on: Boolean) {
    when (feature) {
        KatachiFeature.TemplateGeneration -> templateGenerationEnabled = on
        KatachiFeature.Editor -> editorEnabled = on
        KatachiFeature.Script -> scriptEnabled = on
        KatachiFeature.Mcp -> mcpEnabled = on
    }
}

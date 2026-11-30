package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.ScenarioHarness
import me.tbsten.katachi.intellij.testing.module

abstract class SyntheticDefinitionScenarioTestBase {
    internal fun ScenarioHarness.id(template: String) = TemplateId(arch.id, template)

    internal fun ScenarioHarness.groupTitles() = ui().items.filterIsInstance<ListItemUi.GroupHeader>().map { it.title }

    internal fun ScenarioHarness.fieldsOf(template: String) = form(id(template)).fields
}

/**
 * `synthetic-structure.json` as katachi 0.3 wrote it, when `other.Wildcard` was below `":feature:*".module { }`:
 * kept by hand since katachi 0.4 removed `.module { }`, so that a module capture stays covered.
 */
internal const val MODULE_CAPTURE: String = "handwritten-module-capture"

/** [this] JSON as a katachi from before `modulePlacements` writes it: the key dropped. */
internal fun String.withoutModulePlacements(): String {
    val start = indexOf(",\n  \"modulePlacements\"")
    check(start >= 0) { "no modulePlacements in the fixture" }
    return substring(0, start) + "\n}\n"
}

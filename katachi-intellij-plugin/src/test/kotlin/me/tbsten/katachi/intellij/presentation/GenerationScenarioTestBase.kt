package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.ScenarioHarness

abstract class GenerationScenarioTestBase {
    internal fun ScenarioHarness.fillRepository(name: String = "User") {
        check(repository)
        input(repository, "name", name)
    }

    internal fun ScenarioHarness.resultFileNames(id: TemplateId) = result(id).files.map { "${it.name} ${it.badge} ${it.note.orEmpty()}".trim() }
}

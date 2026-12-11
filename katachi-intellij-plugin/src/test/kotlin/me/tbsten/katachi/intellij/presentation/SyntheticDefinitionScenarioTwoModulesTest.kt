package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.ScenarioHarness
import me.tbsten.katachi.intellij.testing.module
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same Role name in a second definition module. */
class SyntheticDefinitionScenarioTwoModulesTest : SyntheticDefinitionScenarioTestBase() {
    @Test
    fun `2つ目の定義モジュールに同じ役割名があればモジュールの帯で分かれそれぞれ別に生成する`() = runBlocking {
        val s = ScenarioHarness(this)
        s.loadJson = ContractFixtures.json("synthetic-structure")
        val second = module(":arch-b")
        s.addModule(second, ContractFixtures.json("synthetic-second"))
        s.open()
        val bands = s.ui().items.filterIsInstance<ListItemUi.ModuleHeader>()
        assertEquals(listOf(":arch-a", ":arch-b"), bands.map { it.title })
        assertEquals(listOf("0/7", "0/6"), bands.map { it.counter })
        val otherAllTypes = TemplateId(second.id, "AllTypes")
        assertTrue(otherAllTypes in s.rowIds())

        s.check(s.id("AllTypes"))
        s.check(otherAllTypes)
        s.input(s.id("AllTypes"), "name", "User")
        s.input(s.id("AllTypes"), "count", "1")
        s.input(s.id("AllTypes"), "mode", "Compact")
        s.input(otherAllTypes, "count", "2")
        s.input(otherAllTypes, "mode", "Compact")
        val result = s.generate()
        assertEquals(listOf(s.id("AllTypes"), otherAllTypes), result.report.templateIds)
        assertEquals(listOf("1", "2"), s.katachi.runs.map { it["count"] })
    }
}

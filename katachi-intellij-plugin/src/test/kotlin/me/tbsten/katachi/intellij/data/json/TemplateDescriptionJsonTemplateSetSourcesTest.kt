package me.tbsten.katachi.intellij.data.json

import me.tbsten.katachi.intellij.model.groupOrderOf
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.DefinitionFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Template sets read from JSON without them and from the definition JSON's templates, and the order of their rows. */
class TemplateDescriptionJsonTemplateSetSourcesTest : TemplateDescriptionJsonTemplateSetTestBase() {
    @Test
    fun `templateSetsの無いJSONは組が0行で他は今のまま`() {
        for (name in listOf("arch-a", "arch-b", "capture", "sample-jvm", "sample-android-with-captures", "sample-kmp")) {
            assertTrue(name, ContractFixtures.templates(name).none { it.set != null })
        }
        val text = ContractFixtures.json("synthetic-template-set")
        val without = text.substring(0, text.indexOf("\"templateSets\"")).trimEnd().removeSuffix(",") + "\n}"
        assertEquals(rows.take(4), parse(without))
    }

    @Test
    fun `templateSetDetailsの型違いは位置つきの版の不一致にする`() {
        val json = """{"templates":[],"details":[],"templateSets":[],
            "templateSetDetails":[{"templateSet":"A","parameters":[],"members":"x","exampleCommand":""}]}"""
        val failure = assertThrows(KatachiIncompatibleTemplateJsonException::class.java) { parse(json) }
        assertTrue(failure.message, failure.message!!.contains("templateSetDetails[0].members"))
    }

    @Test
    fun `定義JSONのtemplatesの中の組も読める`() {
        val definition = DefinitionFixtures.parsed("synthetic-definition-template-set")
        assertEquals(listOf("Starter", "feature.NewFeature", "feature.Broken"), definition.templates.filter { it.set != null }.map { it.template })
    }

    @Test
    fun `定義JSONのtemplatesの中のtemplateSetDetailsの型違いはtemplates配下の位置で報告される`() {
        val text = DefinitionFixtures.definitionText("synthetic-definition-template-set")
        val from = text.indexOf("\"templateSetDetails\"")
        val broken = text.substring(0, from) + text.substring(from).replaceFirst("\"members\": [", "\"members\": \"x\", \"ignored\": [")
        val failure = assertThrows(KatachiIncompatibleDefinitionJsonException::class.java) {
            parseDefinitionJson(broken, DefinitionFixtures.path("synthetic-definition-template-set"))
        }
        assertTrue(failure.location, failure.location.contains("templates.templateSetDetails[0].members"))
    }

    @Test
    fun `組の行はgroupの見出しの下でテンプレートの後に宣言の順で並ぶ`() {
        val ordered = groupOrderOf(rows).map { it.template }
        assertEquals(
            listOf("Starter", "feature.FeatureScreen", "feature.FeatureViewModel", "feature.NewFeature", "feature.Broken", "shared.Logger", "ui.Screen"),
            ordered,
        )
    }
}

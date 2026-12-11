package me.tbsten.katachi.intellij.data.json

import me.tbsten.katachi.intellij.testing.ContractFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Template description JSON written oddly: cut off, trailing garbage, a BOM, one line, unicode escapes. */
class TemplateDescriptionJsonParserTextFormTest : TemplateDescriptionJsonParserTestBase() {
    @Test
    fun `途中で切れたJSONは壊れたJSONにする`() {
        val whole = ContractFixtures.json("arch-a")
        for (cut in listOf(1, whole.length / 3, whole.length / 2, whole.length - 3)) {
            assertThrows("cut at $cut", KatachiMalformedTemplateJsonException::class.java) { parse(whole.substring(0, cut)) }
        }
    }

    @Test
    fun `文書の後ろにゴミがあれば壊れたJSONにする`() {
        assertThrows(KatachiMalformedTemplateJsonException::class.java) { parse("""{"templates": [], "details": []} x""") }
    }

    @Test
    fun `BOMつきでも読む`() {
        assertEquals(emptyList<Any>(), parse("\uFEFF{\"templates\": [], \"details\": []}"))
    }

    @Test
    fun `整形に頼らず1行のJSONも読む`() {
        val oneLine = ContractFixtures.json("arch-b").replace(Regex("""\n\s*"""), "")
        assertEquals("data.Repository", parse(oneLine).single().roleName)
    }

    @Test
    fun `ユニコードエスケープを戻す`() {
        val templates = parse(
            """{"templates": [{"template": "a.X", "id": null, "title": "\u30ea\u30dd\u0001\/", "roleName": "a.X", "summary": null, "parameterNames": [], "conflict": false}], "details": []}""",
        )
        assertEquals("リポ\u0001/", templates.single().summary.title)
    }
}

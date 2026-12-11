package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.testing.setTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Template set rows without details, and set fields with candidates. */
class TemplateSetRowsDetailsTest : TemplateSetRowsTestBase() {
    @Test
    fun `詳細の無い組の行はバッジだけでメンバの行を出さない`() {
        val broken = ModuleTemplate(arch, setTemplate("feature.Broken", emptyList(), unavailable = true))

        val set = uiRowOf(stateOf(broken), broken).set ?: throw AssertionError("set row")

        assertEquals("set", set.badge)
        assertNull(set.memberLine)
        assertNull(set.memberTooltip)
    }

    @Test
    fun `候補の付いた組の欄は複数行の切り替えを持たず、候補の無い欄は持つ`() {
        val form = FormState(selected = listOf(setRow.id), expanded = setOf(setRow.id))
        val base = stateOf(setRow, form = form)
        val withCandidates = base.copy(
            captureCandidates = mapOf(FieldId(setRow.id, "feature") to CandidateList(listOf("home"), directoryPattern = "feature/{value}")),
        )

        fun fieldOf(state: KatachiScreenState) = (uiRowOf(state, setRow).body as RowBodyUi.Form).form.fields.single() as FieldUi.Text

        assertNull(fieldOf(withCandidates).isMultiline)
        assertNull(fieldOf(withCandidates).multilineTooltip)
        assertEquals(false, fieldOf(base).isMultiline)
    }
}

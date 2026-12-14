package me.tbsten.katachi.intellij.presentation.rules

import me.tbsten.katachi.intellij.model.CaptureRef
import me.tbsten.katachi.intellij.model.DefinitionState
import me.tbsten.katachi.intellij.model.DefinitionUnavailableReason
import me.tbsten.katachi.intellij.model.Freshness
import me.tbsten.katachi.intellij.testing.definitionModel
import me.tbsten.katachi.intellij.testing.definitionSnapshot
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.noRoleInput
import me.tbsten.katachi.intellij.testing.noRoleSnapshot
import me.tbsten.katachi.intellij.testing.roleModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** When to start reading the definition, and files whose capture values do not line up. */
class NoRoleDecisionTableLoadingTest : NoRoleDecisionTableTestBase() {
    @Test
    fun `定義を読み始めるのは未読み込みと読み込みを止めていた状態が戻ったときだけで設定が off なら読み始めない`() {
        val ready = DefinitionState.Ready(listOf(noRoleSnapshot()), Freshness.Fresh)
        val disabled = DefinitionState.Unavailable(DefinitionUnavailableReason.LoadingWithoutUserDisabled, null)
        val states = mapOf(
            "NotLoaded" to DefinitionState.NotLoaded,
            "disabled" to disabled,
            "other unavailable" to DefinitionState.Unavailable(DefinitionUnavailableReason.NoDefinition, null),
            "Loading" to DefinitionState.Loading(null),
            "Ready" to ready,
        )
        val expectedWhenOn = setOf("NotLoaded", "disabled")
        for ((name, state) in states) {
            assertEquals("$name on", name in expectedWhenOn, shouldEnsureDefinitionLoaded(state, loadWithoutUser = true))
            assertFalse("$name off", shouldEnsureDefinitionLoaded(state, loadWithoutUser = false))
        }
    }

    @Test
    fun `capture の値が揃わないファイルは katachi の CaptureMismatch の文で出て 近い Role は付かない`() {
        val screen = roleModel(
            "feature.Screen",
            layoutEntry("feature/*/src/*/*Screen.kt", captures = listOf(CaptureRef("feature", 1), CaptureRef("feature", 3), CaptureRef("feature", 4, 0, "pascalCase"))),
        )
        val snapshot = definitionSnapshot(definitionModel(screen))
        val decision = noRole(noRoleInput("feature/home/src/settings/HomeScreen.kt", snapshot))

        val note = decision.captureMismatch ?: throw AssertionError("not a capture mismatch: $decision")
        assertEquals("feature.Screen", note.roleName)
        assertEquals(listOf("capture(\"feature\")"), note.disagreeingNames)
        assertEquals(
            listOf("feature: \"home\" at level 2, \"settings\" at level 4 (expected \"home\")", "feature.pascalCase: \"Home\" at level 5"),
            note.lines,
        )
        assertEquals("feature/home/src/home/HomeScreen.kt", note.expectedPath)
        assertEquals(emptyList<Any>(), decision.nearby)
        assertEquals(null, decision.unexpectedUnder)
    }
}

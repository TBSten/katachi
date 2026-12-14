package me.tbsten.katachi.intellij.ide.gutter

import me.tbsten.katachi.intellij.model.DefinitionState
import me.tbsten.katachi.intellij.model.DefinitionUnavailableReason
import me.tbsten.katachi.intellij.model.Freshness
import me.tbsten.katachi.intellij.testing.DefinitionStateScripts
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.fileRoles

/** Declaration markers while the stream of states changes. */
internal class DeclarationLineMarkerStateFlowTest : DeclarationLineMarkerTestBase() {
    fun `test 状態の列を流すと 答えのある間は出し続け 古い答えには stale を付ける`() {
        definitions.answer(lightPath(serviceFile), fileRoles(GutterFixtures.SERVICE_PATH, service))
        definitions.explain(lightPath(serviceFile), allowedService())
        myFixture.configureByText(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)
        val states = DefinitionStateScripts.standardCycle(snapshot) +
            DefinitionState.Unavailable(DefinitionUnavailableReason.LoadFailed, DefinitionState.Ready(listOf(snapshot), Freshness.Fresh))
        definitions.play(states) { state ->
            val marks = redrawn()
            val answer = when (state) {
                DefinitionState.NotLoaded -> null
                is DefinitionState.Loading -> state.previous
                is DefinitionState.Ready -> state
                is DefinitionState.Unavailable -> state.previous
            }
            if (answer == null) {
                assertEquals("$state", emptyList<DrawnMark>(), marks)
            } else {
                val stale = answer.freshness is Freshness.Stale || state is DefinitionState.Unavailable
                assertEquals("$state", 1, marks.size)
                // A failed reload adds a line saying why under the first, which is the one that carries the mark.
                assertEquals("$state", stale, marks.single().tooltip!!.substringBefore("<br>").endsWith("(stale)"))
            }
        }
    }
}

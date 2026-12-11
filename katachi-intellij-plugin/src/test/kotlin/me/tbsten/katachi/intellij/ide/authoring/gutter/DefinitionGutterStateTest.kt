package me.tbsten.katachi.intellij.ide.authoring.gutter

import me.tbsten.katachi.intellij.model.DefinitionErrorsEvent
import me.tbsten.katachi.intellij.model.DefinitionState
import me.tbsten.katachi.intellij.model.DefinitionUnavailableReason
import me.tbsten.katachi.intellij.model.Freshness
import me.tbsten.katachi.intellij.model.StaleReason
import me.tbsten.katachi.intellij.testing.definitionModel
import me.tbsten.katachi.intellij.testing.declaredAt
import me.tbsten.katachi.intellij.testing.definitionSnapshot
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.roleModel
import me.tbsten.katachi.intellij.testing.module

/** The definition gutter with many files, Roles of the same name, and old or stale answers. */
internal class DefinitionGutterStateTest : DefinitionGutterTestSupport() {
    fun `test 200 を超えるファイルは 残りの数を言う行で切られる`() {
        val many = (1..250).map { "core/service/S$it.kt" }
        openDefinition()
        readDefinition(serviceRole(many, templated = false))

        val menu = definitionMarks().single().menu

        assertEquals("katachi: domain.Service — 250 files", definitionMarks().single().tooltip)
        assertEquals(listOf("(disabled) … and 50 more (open the tool window)"), menu.shown().filter { it.contains("…") })
    }

    fun `test 同じ名前の役割が2つあるときは それぞれの ◆ が 自分の行に近い方の役割の件数を言う`() {
        val near = roleModel("a.Model", layoutEntry("a/*Model.kt", matchedFiles = listOf("a/One.kt")).declaredAt(ROLE_FILE, 3)).declaredAt(ROLE_FILE, 2)
        val far = roleModel("b.Model", layoutEntry("b/*Model.kt", matchedFiles = listOf("b/One.kt", "b/Two.kt")).declaredAt(ROLE_FILE, 9)).declaredAt(ROLE_FILE, 8)
        val source = "fun definitions() {\n    \"Model\".role {\n        \"*Model\".ktFile()\n    }\n\n\n\n    \"Model\".role {\n        \"*Model\".ktFile()\n    }\n}\n"
        openDefinition(source)
        snapshot = definitionSnapshot(definitionModel(near, far, projectRoot = root), module(":arch"))
        definitions.emit(DefinitionState.Ready(listOf(snapshot), Freshness.Fresh))

        val marks = definitionMarks()

        assertEquals(listOf(2 to "katachi: a.Model — 1 file", 8 to "katachi: b.Model — 2 files"), marks.map { it.line to it.tooltip })
    }

    // F-12: the states, as the real daemon draws them.
    fun `test 状態の列 読み込み前は出ず 答えがあれば出し続け 古い答えには stale が付き 古すぎる katachi では出ない`() {
        writeFiles()
        openDefinition()
        val fresh = DefinitionState.Ready(listOf(definitionSnapshotOf()), Freshness.Fresh)
        val stale = DefinitionState.Ready(fresh.definitions, Freshness.Stale(tick(), StaleReason.DefinitionChanged))
        val steps = listOf<Pair<DefinitionState, String?>>(
            DefinitionState.NotLoaded to null,
            fresh to "katachi: domain.Service — 3 files",
            DefinitionState.Loading(fresh) to "katachi: domain.Service — 3 files",
            stale to "katachi: domain.Service — 3 files (stale)",
            DefinitionState.Unavailable(DefinitionUnavailableReason.LoadFailed, fresh) to "katachi: domain.Service — 3 files (stale)",
            fresh to "katachi: domain.Service — 3 files",
            DefinitionState.Unavailable(DefinitionUnavailableReason.KatachiTooOld, fresh) to null,
        )

        definitions.play(steps.map { it.first }) { state ->
            val expected = steps.first { it.first === state }.second
            assertEquals("$state", listOfNotNull(expected), definitionMarks().filter { it.line == 2 }.map { it.tooltip })
        }
        assertTrue("the first look asked the definition to load", definitions.ensureLoadedCalls >= 1)
    }

    fun `test katachi が定義に誤りを見つけている間は 前の答えの件数を stale つきで出す`() {
        writeFiles()
        openDefinition()
        readDefinition()
        assertEquals("katachi: domain.Service — 3 files", definitionMarks().first().tooltip)

        definitions.emitErrors(DefinitionErrorsEvent.LoadRejected(listOf(rejection()), tick()))

        assertEquals("katachi: domain.Service — 3 files (stale)", definitionMarks().first().tooltip)
    }
}

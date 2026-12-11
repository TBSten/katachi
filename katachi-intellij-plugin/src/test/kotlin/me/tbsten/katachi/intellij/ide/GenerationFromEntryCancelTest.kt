package me.tbsten.katachi.intellij.ide

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import me.tbsten.katachi.intellij.presentation.entry.LedgerEntry
import java.nio.file.Files

/** Closing the project during generation cancels Gradle. */
internal class GenerationFromEntryCancelTest : GenerationFromEntryFailureTestBase() {
    fun `test 生成中にプロジェクトを閉じると Gradle にキャンセルが届き仮の中身が残る`() {
        loaded()
        val gate = CompletableDeferred<Unit>()
        val plan = writes(gate = gate)
        gradle.plans += plan
        service.generateFromEntry(request())
        waitUntil("the build waits") { plan.reachedGate.isCompleted }

        // What closing the project does to the service: its scope is cancelled.
        scope.cancel()

        waitUntil("the build is cancelled") { gradle.cancelled }
        assertTrue(Files.readString(target).contains("katachiTemplate"))
        waitUntil("the ledger says failed") { service.ledger.entryOf(target) is LedgerEntry.Failed }
    }
}

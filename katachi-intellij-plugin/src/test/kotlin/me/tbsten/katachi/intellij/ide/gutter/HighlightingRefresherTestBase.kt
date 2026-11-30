package me.tbsten.katachi.intellij.ide.gutter

import com.intellij.testFramework.PlatformTestUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import me.tbsten.katachi.intellij.AnalysisTestBase
import me.tbsten.katachi.intellij.ide.definition.FakeDefinitionModelService
import me.tbsten.katachi.intellij.ide.sarif.FakeViolationsService
import me.tbsten.katachi.intellij.testing.definitionModel
import me.tbsten.katachi.intellij.testing.definitionSnapshot
import java.util.concurrent.CopyOnWriteArrayList

internal abstract class HighlightingRefresherTestBase : AnalysisTestBase() {
    internal lateinit var scope: CoroutineScope

    internal lateinit var refresher: HighlightingRefresher

    internal val restarts = CopyOnWriteArrayList<String>()

    internal val definitions = FakeDefinitionModelService()

    internal val violations = FakeViolationsService()

    internal val snapshot = definitionSnapshot(definitionModel())

    override fun setUp() {
        super.setUp()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        refresher = HighlightingRefresher(project, scope)
        refresher.restarter = { reason, roots -> restarts += "$reason @ ${roots.joinToString()}" }
    }

    override fun tearDown() {
        try {
            scope.cancel()
        } finally {
            super.tearDown()
        }
    }

    /** Waits past the settling time and returns the restarts made meanwhile. */
    internal fun settled(): List<String> {
        // A draw that is owed ends on the refresher's own record (isBusy); the window is only for "nothing is drawn".
        val deadline = System.currentTimeMillis() + HighlightingRefresher.SETTLE_MILLIS * 3
        PlatformTestUtil.waitWithEventsDispatching("settle", { System.currentTimeMillis() > deadline && !refresher.isBusy }, 5)
        return restarts.toList().also { restarts.clear() }
    }

    internal fun seq() = redrawSeq(project, refresher)

    /** For a change that is owed a draw: waits for the refresher's own record of it (no clock), then the window shows no second one. */
    internal fun settledAfter(since: Long): List<String> {
        awaitRedraw(since, definitions, refresher)
        return settled()
    }

    internal companion object {
        // One round in a few dozen inverts the records without the lock, so a run without it fails most of the time.
        const val RACE_ROUNDS = 60
    }
}

package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import me.tbsten.katachi.intellij.data.detect.SyncedModule
import me.tbsten.katachi.intellij.data.detect.SyncedProject
import me.tbsten.katachi.intellij.data.detect.SyncedRoot
import me.tbsten.katachi.intellij.data.load.LoadResult
import me.tbsten.katachi.intellij.data.placement.PlacementIndexState
import me.tbsten.katachi.intellij.data.placement.PlacementUnavailableReason
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.module
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reloading for generation, and sync data without a definition module. */
class EnsureLoadedViewModelGenerationTest : EnsureLoadedViewModelTestBase() {
    // covers: 論点18
    @Test
    fun `katachi の定義モジュールが無い同期データでは Gradle を走らせず索引は一度も読み込み中にならない`() {
        synced = SyncedProject.Synced(listOf(SyncedRoot(ROOT, "project", listOf(SyncedModule(":app", ROOT.resolve("app"), setOf("build"), null)))))
        val seen = mutableListOf<PlacementIndexState>()
        dispatcher.afterTask = { seen += indexState() }

        send(KatachiIntent.EnsureLoaded)

        assertTrue(runner.requests.isEmpty())
        assertEquals(PlacementIndexState.Unavailable(PlacementUnavailableReason.NoDefinition), indexState())
        assertFalse(seen.toString(), seen.any { it == PlacementIndexState.Loading })
    }

    // covers: 論点11
    @Test
    fun `生成のための作り直しはその定義だけを読み直してほかの定義の一覧を残す`() {
        synced = syncedWith(archA, archB)
        send(KatachiIntent.EnsureLoaded)
        var result: LoadResult? = null

        scope.launch { result = vm.reloadForGeneration(archB) }
        dispatcher.runAll()

        assertTrue(result is LoadResult.Loaded)
        assertEquals(listOf(":arch-b:katachiInternalTemplatesJson"), runner.requests.last().taskNames)
        assertEquals(listOf(":arch-a", ":arch-b"), vm.state.value.snapshots.map { it.module.gradlePath })
    }

    // covers: 論点11
    @Test
    fun `生成のための作り直しは走っている読み込みが終わってから Gradle を走らせる`() {
        val gate = CompletableDeferred<Unit>()
        loadGate = gate
        send(KatachiIntent.EnsureLoaded)
        var result: LoadResult? = null

        scope.launch { result = vm.reloadForGeneration(archA) }
        dispatcher.runAll()
        assertEquals(1, runner.requests.size)
        assertEquals(null, result)

        loadGate = null
        gate.complete(Unit)
        dispatcher.runAll()
        assertEquals(2, runner.requests.size)
        assertTrue(result is LoadResult.Loaded)
    }

    @Test
    fun `入口の生成が書くと届け出たファイルは定義の変更と見なさない`() {
        val target = ROOT.resolve("arch-a/src/main/kotlin/Generated.kt")
        assertFalse(vm.isOwnWrite(target))

        vm.registerOwnWrite(target)

        assertTrue(vm.isOwnWrite(target))
    }
}

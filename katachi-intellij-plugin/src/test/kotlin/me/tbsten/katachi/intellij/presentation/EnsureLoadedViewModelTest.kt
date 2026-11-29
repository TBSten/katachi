package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CompletableDeferred
import me.tbsten.katachi.intellij.data.placement.PlacementIndexState
import me.tbsten.katachi.intellij.data.placement.PlacementUnavailableReason
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.module
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The list loaded once for the tool window and the entries (issues 11, 18, decision 16), played on a
 * [ManualDispatcher] so that "nothing more ran" is checked after every queued task, without waiting.
 */
class EnsureLoadedViewModelTest : EnsureLoadedViewModelTestBase() {
    // covers: 論点11
    @Test
    fun `最初の EnsureLoaded で同期データから定義を見つけて一覧を1回だけ読み込む`() {
        send(KatachiIntent.EnsureLoaded)

        assertEquals(listOf(listOf(":arch-a:katachiInternalTemplatesJson")), runner.requests.map { it.taskNames })
        assertEquals(ScreenPhase.Ready, vm.state.value.phase)
        assertTrue(vm.loadStarted.value)
        assertTrue(indexState() is PlacementIndexState.Ready)
    }

    // covers: 論点18
    @Test
    fun `読み込み中と読み込み後に EnsureLoaded が何度来ても読み込みは増えない`() {
        val gate = CompletableDeferred<Unit>()
        loadGate = gate
        send(KatachiIntent.EnsureLoaded)
        assertTrue(runner.reachedGate.isCompleted)
        assertEquals(PlacementIndexState.Loading, indexState())

        repeat(5) { send(KatachiIntent.EnsureLoaded) }
        gate.complete(Unit)
        dispatcher.runAll()
        repeat(5) { send(KatachiIntent.EnsureLoaded) }

        assertEquals(1, runner.requests.size)
        assertFalse(vm.isLoadRunning)
    }

    // covers: 論点11
    @Test
    fun `EnsureLoaded で読み込んだ後にツールウィンドウを開いても読み込み直さずその一覧を出す`() {
        send(KatachiIntent.EnsureLoaded)
        val loaded = vm.state.value

        send(KatachiIntent.Opened, KatachiIntent.Opened)

        assertEquals(1, runner.requests.size)
        assertEquals(loaded.snapshots, vm.state.value.snapshots)
        assertEquals(ScreenPhase.Ready, vm.state.value.phase)
    }

    // covers: 論点11
    @Test
    fun `ツールウィンドウで読み込んだ後の EnsureLoaded は何もしない`() {
        send(KatachiIntent.Opened)

        send(KatachiIntent.EnsureLoaded, KatachiIntent.EnsureLoaded)

        assertEquals(1, runner.requests.size)
    }

    // covers: 論点11
    @Test
    fun `利用者の操作なしの読み込みが OFF なら EnsureLoaded でも同期の完了でも Gradle を走らせない`() {
        autoLoad = false

        send(KatachiIntent.EnsureLoaded, KatachiIntent.EnsureLoaded)
        synced = syncedWith(archA, archB)
        send(KatachiIntent.SyncCompleted)

        assertTrue(runner.requests.isEmpty())
        assertFalse(vm.loadStarted.value)
        assertEquals(PlacementIndexState.Unavailable(PlacementUnavailableReason.LoadingWithoutUserDisabled), indexState())
    }

    // covers: 論点11
    @Test
    fun `OFF でもキャッシュの JSON があればそれだけで一覧と索引ができる`() {
        autoLoad = false
        fs.write(archA.templateDescriptionJson, ContractFixtures.json("arch-a"))

        send(KatachiIntent.EnsureLoaded)

        assertTrue(runner.requests.isEmpty())
        assertTrue(vm.state.value.snapshots.isNotEmpty())
        assertTrue(indexState() is PlacementIndexState.Ready)
    }

    // covers: 論点11
    @Test
    fun `OFF で探しただけの後でもツールウィンドウを開けば利用者の操作として読み込む`() {
        autoLoad = false
        send(KatachiIntent.EnsureLoaded)

        send(KatachiIntent.Opened)

        assertEquals(1, runner.requests.size)
        assertEquals(ScreenPhase.Ready, vm.state.value.phase)
    }

    // covers: 論点11
    // The entries' half of V2 M3: they must send EnsureLoaded again while the index says
    // LoadingWithoutUserDisabled, and the ViewModel then loads with the setting turned back on.
    @Test
    fun `OFF で探しただけの後に ON へ戻せば次の EnsureLoaded で読み込んで索引が使えるようになる`() {
        autoLoad = false
        send(KatachiIntent.EnsureLoaded)
        assertEquals(PlacementIndexState.Unavailable(PlacementUnavailableReason.LoadingWithoutUserDisabled), indexState())

        autoLoad = true
        send(KatachiIntent.EnsureLoaded)

        assertEquals(1, runner.requests.size)
        assertTrue(vm.loadStarted.value)
        assertTrue(indexState() is PlacementIndexState.Ready)
    }

    // covers: 論点11
    @Test
    fun `一度読み込んだ後の同期の完了で定義モジュールが増えていれば読み直す`() {
        send(KatachiIntent.EnsureLoaded)
        synced = syncedWith(archA, archB)

        send(KatachiIntent.SyncCompleted)

        assertEquals(2, runner.requests.size)
        assertEquals(listOf(":arch-a", ":arch-b"), vm.state.value.snapshots.map { it.module.gradlePath })
    }

    // covers: 論点11
    @Test
    fun `まだ誰も読み込んでいなければ同期の完了では読み込まない`() {
        send(KatachiIntent.SyncCompleted)

        assertTrue(runner.requests.isEmpty())
        assertEquals(PlacementIndexState.NotLoaded, indexState())
    }
}

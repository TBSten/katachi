package me.tbsten.katachi.intellij.data.sarif

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import me.tbsten.katachi.intellij.data.gradle.GradleRunOutcome
import me.tbsten.katachi.intellij.model.ViolationsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** ViolationsStore when the check does not compile, fails after writing SARIF, or throws. */
class ViolationsStoreFailureTest : ViolationsStoreTestBase() {
    @Test
    fun `コンパイルが通らないとき・タスクが無いときは SARIF が無くても案内を出さない`() = runBlocking {
        val store = store()
        checks.output = listOf("e: file:///p/arch/src/test/kotlin/A.kt:3:1 Unresolved reference: Foo", "BUILD FAILED in 3s")
        checks.block = { GradleRunOutcome.Failed }
        store.runCheck(arch.id).await()
        checks.output = listOf("Task 'test' not found in project ':arch'.", "BUILD FAILED in 1s")
        store.runCheck(arch.id).await()
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun `SARIF が書かれて失敗したときは案内を出さない`() = runBlocking {
        val store = store()
        checks.block = {
            write("katachi.sarif", sarif("app/A.kt"))
            GradleRunOutcome.Failed
        }
        store.runCheck(arch.id).await()
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun `読むときの想定外の例外は Unreadable で前の答えを残しサービスの scope に漏らさない`() = runBlocking {
        var explode = false
        val store = store(listSarif = { dir -> if (explode) throw java.io.UncheckedIOException(java.io.IOException("deleted while listing")) else sarifFilesOf(dir) })
        write("katachi.sarif", sarif("app/A.kt"))
        store.read()
        val previous = store.state.value as ViolationsState.Ready
        explode = true
        store.refresh().join()
        val unreadable = store.state.value as ViolationsState.Unreadable
        assertEquals(previous, unreadable.previous)
        assertTrue(unreadable.reason, "UncheckedIOException" in unreadable.reason)
        assertEquals(1, errors.size)
        // The next read that works gives the answer back.
        explode = false
        store.refresh().join()
        assertTrue(store.state.value is ViolationsState.Ready)
    }

    @Test
    fun `検査を走らせる Gradle が例外を投げても Failed で終わり runningChecks から外れる`() = runBlocking {
        val store = store()
        checks.block = { throw IllegalStateException("the daemon died") }
        assertEquals(GradleRunOutcome.Failed, withTimeout(5_000) { store.runCheck(arch.id).await() })
        assertEquals(emptySet<Any>(), store.runningChecks.value)
        assertEquals(1, errors.size)
    }

    @Test
    fun `一覧の前に beforeRead がモジュールごとに呼ばれる`() = runBlocking {
        val store = store(listSarif = { order += "list"; emptyList() }, beforeRead = { order += "before ${it.gradlePath}" })
        store.read()
        assertEquals(listOf("before :arch", "list"), order.toList())
    }
}

package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Continues [CaptureCandidateLoaderTest]. */
class CaptureCandidateLoaderPart2Test : CaptureCandidateLoaderTestBase() {
    @Test
    fun `別スレッドで読み終えた結果は 先にロックを取った忘れる操作に負けて届かない`() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val real = CaptureCandidateLoader(
            scope = CoroutineScope(Dispatchers.Default + scopeJob),
            lister = { directory ->
                reads.add(directory)
                entered.countDown()
                release.await(5, TimeUnit.SECONDS)
                listOf("old")
            },
            ioContext = Dispatchers.Default,
            settle = {},
            onLoaded = { id, list -> synchronized(loaded) { loaded += id to list } },
        )

        synchronized(real.lock) {
            real.request(request())
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            release.countDown()
            // The read ends on another thread and waits for the lock to deliver; the lock holder gets there first.
            Thread.sleep(150)
            real.forget(field)
        }
        Thread.sleep(150)

        synchronized(loaded) { assertEquals(emptyList<Pair<FieldId, CandidateList?>>(), loaded.toList()) }
    }
}

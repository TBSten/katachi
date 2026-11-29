package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import me.tbsten.katachi.intellij.data.placement.DirectoryLister
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlinx.coroutines.CancellationException

/** [CaptureCandidateLoader] (design ide-review-screens 3.3): waits, reads in the background, drops what a newer request replaced. */
class CaptureCandidateLoaderTest : CaptureCandidateLoaderTestBase() {
    @Test
    fun `300ms待つ間は読まず 待ち終えてからディスクを読んで届ける`() {
        gate = CompletableDeferred()
        val loader = loader()

        loader.request(request())
        drain()
        assertTrue(reads.isEmpty())
        assertTrue(loaded.isEmpty())

        gate.complete(Unit)
        drain()
        assertEquals(listOf(root.resolve("app")), reads)
        assertEquals(listOf(field to CandidateList(listOf("home", "settings"), 0, "app/{value}")), loaded)
    }

    @Test
    fun `読み終わる前に手前の階層が変わったら古い結果は捨てて新しい結果だけ届ける`() {
        val loader = loader()
        loader.request(request(area = "app"))
        edt.runAll() // 待ちを抜けて ディスクの読みが io に積まれた状態

        loader.request(request(area = "lib"))
        drain()

        assertEquals(listOf(field to CandidateList(listOf("core"), 0, "lib/{value}")), loaded)
    }

    @Test
    fun `読み終えた結果が届く前に新しい要求が来ても 古い方は届かない`() {
        val loader = loader()
        loader.request(request(area = "app"))
        edt.runAll()
        io.runAll() // 読み終わり 戻りが edt に積まれた

        loader.request(request(area = "lib"))
        drain()

        assertEquals(listOf(listOf("core")), loaded.map { it.second?.values })
    }

    @Test
    fun `鍵が同じ要求は読み直さず 強制か再読み込みなら読み直す`() {
        val loader = loader()
        loader.request(request(name = "A"))
        drain()

        loader.request(request(name = "B")) // 手前の階層には関わらない値
        drain()
        assertEquals(1, reads.size)

        loader.request(request(name = "B"), force = true)
        drain()
        assertEquals(2, reads.size)

        loader.reloadAll()
        drain()
        assertEquals(3, reads.size)
        assertEquals(3, loaded.size)
    }

    @Test
    fun `手前の階層が決まらないときは ディスクに触れずその場で候補なしと答える`() {
        val loader = loader()

        loader.request(request(area = null))

        assertEquals(listOf(field to null), loaded)
        assertEquals(0, edt.pending + io.pending)
        assertTrue(reads.isEmpty())
    }

    @Test
    fun `読めなかったら候補なしで 原因を知らせる`() {
        lister = DirectoryLister { throw IOException("denied") }
        val loader = loader()

        loader.request(request())
        drain()

        assertEquals(listOf(field to null), loaded)
        assertEquals(listOf("denied"), failures.map { it.message })
    }

    @Test
    fun `IOException以外の失敗も候補なしにして知らせる`() {
        lister = DirectoryLister { throw IllegalStateException("boom") }
        val loader = loader()

        loader.request(request())
        drain()

        assertEquals(listOf(field to null), loaded)
        assertEquals(listOf("boom"), failures.map { it.message })
    }

    @Test
    fun `取り消しは握りつぶさず 失敗にも候補なしにもしない`() {
        lister = DirectoryLister { throw CancellationException("stop") }
        val loader = loader()

        loader.request(request())
        drain()

        assertTrue(loaded.isEmpty())
        assertTrue(failures.isEmpty())
    }

    @Test
    fun `読んでいる最中にスコープが取り消されても何も届かない`() {
        val loader = loader()
        loader.request(request())
        edt.runAll()

        scopeJob.cancel()
        drain()

        assertTrue(loaded.isEmpty())
        assertTrue(failures.isEmpty())
    }

    @Test
    fun `忘れた欄の読みは届かず 再読み込みの対象からも外れる`() {
        val loader = loader()
        loader.request(request())
        edt.runAll()

        loader.forget(field)
        drain()
        loader.reloadAll()
        drain()

        assertTrue(loaded.isEmpty())
    }
}

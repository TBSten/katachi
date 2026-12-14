package me.tbsten.katachi.intellij.ide.newmenu

import com.intellij.openapi.progress.ProcessCanceledException
import me.tbsten.katachi.intellij.testing.patternTemplate

/** The New menu with many templates and with SDK calls that throw. */
internal class NewMenuRobustnessTest : NewMenuTestSupport() {
    // covers: 論点4
    fun `test 500 テンプレートでも update と getChildren は 50ms を超えず Gradle を走らせない`() {
        val many = List(500) { patternTemplate("g${it % 10}.T$it", "feature/src/main/com/example/feature/\${feature}/g$it/\${name}T$it.kt") }
        installReadyMenu(*many.toTypedArray())
        val directory = directory("$example/feature/home")
        val requests = gradle.requests.size
        fun once(): Long {
            val event = eventOn(directory)
            val start = System.nanoTime()
            group.update(event)
            assertEquals(500, leavesOf(group.getChildren(event)).size)
            return (System.nanoTime() - start) / 1_000_000
        }
        repeat(5) { once() }

        val median = List(20) { once() }.sorted()[10]

        assertTrue("median ${median}ms", median < 50)
        assertEquals(requests, gradle.requests.size)
    }

    // covers: 論点2
    fun `test SDK の呼び出しが例外を投げても update は失敗せず隠れる`() {
        installReadyMenu(screen)
        val event = eventWith(brokenView(IllegalStateException("the view is gone")))

        assertFalse(visibleAfterUpdate(event))
    }

    // covers: 論点2
    fun `test ProcessCanceledException は握らず伝わる`() {
        installReadyMenu(screen)
        val event = eventWith(brokenView(ProcessCanceledException()))

        try {
            group.update(event)
            fail("the cancellation must reach the platform")
        } catch (expected: ProcessCanceledException) {
            // The platform restarts the update.
        }
    }
}

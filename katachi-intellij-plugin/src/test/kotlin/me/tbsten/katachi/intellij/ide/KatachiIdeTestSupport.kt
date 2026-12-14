package me.tbsten.katachi.intellij.ide

import com.intellij.openapi.util.io.NioFiles
import com.intellij.testFramework.PlatformTestUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import java.nio.file.DirectoryNotEmptyException
import java.nio.file.Path

// How KatachiIdeTestBase stops what a test left running and removes its folder.

private const val SCOPE_STOP_TIMEOUT_MILLIS = 10_000L
private const val DELETE_RETRIES = 5

/**
 * Cancels this scope and waits (up to [SCOPE_STOP_TIMEOUT_MILLIS]) until its coroutines have stopped, dispatching the
 * EDT meanwhile: `cancel()` alone does not wait, and a fake Gradle still writing under the test's root then makes the
 * delete after it fail with `DirectoryNotEmptyException`.
 */
internal fun CoroutineScope.cancelAndWaitDispatchingEdt() {
    val job = coroutineContext[Job]
    cancel()
    if (job == null) return
    val deadline = System.nanoTime() + SCOPE_STOP_TIMEOUT_MILLIS * 1_000_000
    while (!job.isCompleted && System.nanoTime() < deadline) {
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        Thread.sleep(10)
    }
}

/**
 * Deletes [root]. A write that cannot be cancelled (a fake Gradle that was already inside `Files.write`) may still
 * land while the folder is being removed, so a `DirectoryNotEmptyException` is retried a few times.
 */
internal fun deleteAfterBackgroundWritesStop(root: Path) {
    repeat(DELETE_RETRIES) {
        try {
            NioFiles.deleteRecursively(root)
            return
        } catch (_: DirectoryNotEmptyException) {
            Thread.sleep(50)
        }
    }
    NioFiles.deleteRecursively(root)
}

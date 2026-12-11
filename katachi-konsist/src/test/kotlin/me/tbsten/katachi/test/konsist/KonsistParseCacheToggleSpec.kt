@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.types.shouldNotBeSameInstanceAs
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.internal.ParsedFileCache

/** What the parse cache does not keep: a file written a moment ago, and anything while it is disabled. */
class KonsistParseCacheToggleSpec : FreeSpec({
    beforeEach {
        ParsedFileCache.enabled = true
        ParsedFileCache.clear()
        // The fixtures are written a moment before they are parsed. Only the spec about the
        // window itself puts it back.
        ParsedFileCache.racyWindowNanos = 0
    }
    afterSpec {
        ParsedFileCache.enabled = true
        ParsedFileCache.racyWindowNanos = ParsedFileCache.DEFAULT_RACY_WINDOW_NANOS
        ParsedFileCache.clear()
    }

    "書いたばかりのファイルはキャッシュしない" {
        ParsedFileCache.racyWindowNanos = ParsedFileCache.DEFAULT_RACY_WINDOW_NANOS
        fixtureProject("src/InternalThing.kt" to INTERNAL_THING_KT) { root ->
            val first = parsedFilesOf(root).single()
            val second = parsedFilesOf(root).single()

            second shouldNotBeSameInstanceAs first
        }
    }

    "無効にすると毎回解析する" {
        ParsedFileCache.enabled = false
        fixtureProject("src/InternalThing.kt" to INTERNAL_THING_KT) { root ->
            val first = parsedFilesOf(root).single()
            val second = parsedFilesOf(root).single()

            second shouldNotBeSameInstanceAs first
        }
    }

    "無効にするとそれまでの解析を捨て、有効に戻しても返さない" {
        fixtureProject("src/InternalThing.kt" to INTERNAL_THING_KT) { root ->
            val first = parsedFilesOf(root).single()
            ParsedFileCache.enabled = false
            ParsedFileCache.enabled = true
            val second = parsedFilesOf(root).single()

            second shouldNotBeSameInstanceAs first
        }
    }
})

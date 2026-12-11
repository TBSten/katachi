@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import java.io.File
import java.nio.file.Files
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.internal.ParsedFileCache

/** Konsist's parse cache returns an old parse only for a file that has not changed, however it was changed. */
class KonsistParseCacheSpec : FreeSpec({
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

    "変わっていないファイルは2回目の run で解析し直さない" {
        fixtureProject("src/InternalThing.kt" to INTERNAL_THING_KT) { root ->
            val first = parsedFilesOf(root).single()
            val second = parsedFilesOf(root).single()

            second shouldBeSameInstanceAs first
        }
    }

    "中身が変わったファイルは解析し直し、新しい中身で判定する" {
        fixtureProject("src/Thing.kt" to INTERNAL_THING_KT) { root ->
            runOver(root) { classes().must { it.hasInternalModifier } }.shouldBeEmpty()

            File(root, "src/Thing.kt").writeText(PUBLIC_THING_KT)

            runOver(root) { classes().must { it.hasInternalModifier } }.rejectedPaths() shouldContainExactly
                listOf("src/Thing.kt")
        }
    }

    "サイズと mtime を元に戻して書き換えても古い解析を返さない" {
        fixtureProject("src/Thing.kt" to INTERNAL_SAME_SIZE_KT) { root ->
            val path = File(root, "src/Thing.kt").toPath()
            runOver(root) { classes().must { it.hasInternalModifier } }.shouldBeEmpty()
            val modified = Files.getLastModifiedTime(path)

            Files.writeString(path, PUBLIC_PADDED_KT)
            Files.setLastModifiedTime(path, modified)
            Files.size(path) shouldBe INTERNAL_SAME_SIZE_KT.length.toLong()

            runOver(root) { classes().must { it.hasInternalModifier } }.rejectedPaths() shouldContainExactly
                listOf("src/Thing.kt")
        }
    }

    "消して同じパスに同じサイズで作り直しても古い解析を返さない" {
        fixtureProject("src/Thing.kt" to INTERNAL_SAME_SIZE_KT) { root ->
            val path = File(root, "src/Thing.kt").toPath()
            runOver(root) { classes().must { it.hasInternalModifier } }.shouldBeEmpty()
            val modified = Files.getLastModifiedTime(path)

            Files.delete(path)
            Files.writeString(path, PUBLIC_PADDED_KT)
            Files.setLastModifiedTime(path, modified)

            runOver(root) { classes().must { it.hasInternalModifier } }.rejectedPaths() shouldContainExactly
                listOf("src/Thing.kt")
        }
    }

    "シンボリックリンクの先が書き換わったら古い解析を返さない" {
        val outside = Files.createTempDirectory("katachi-parse-cache-link")
        try {
            val target = outside.resolve("Thing.kt")
            Files.writeString(target, INTERNAL_THING_KT)
            fixtureProject { root ->
                val link = File(root, "src/Thing.kt").toPath()
                Files.createDirectories(link.parent)
                Files.createSymbolicLink(link, target)
                runOver(root) { classes().must { it.hasInternalModifier } }.shouldBeEmpty()

                // The link itself is untouched: only what it points at changes.
                Files.writeString(target, PUBLIC_THING_KT)

                runOver(root) { classes().must { it.hasInternalModifier } }.rejectedPaths() shouldContainExactly
                    listOf("src/Thing.kt")
            }
        } finally {
            outside.toFile().deleteRecursively()
        }
    }

    "キャッシュから引いても layout が覆わない兄弟ファイルは見えない" {
        fixtureProject(
            "src/PublicThing.kt" to PUBLIC_THING_KT,
            "src/InternalThing.kt" to INTERNAL_THING_KT,
        ) { root ->
            // Both files parsed and cached by the first run.
            parsedFilesOf(root).map { it.name } shouldContainExactly listOf("InternalThing", "PublicThing")

            parsedFilesOf(root, declarations = listOf("InternalThing.kt")).map { it.name } shouldContainExactly
                listOf("InternalThing")
        }
    }
})

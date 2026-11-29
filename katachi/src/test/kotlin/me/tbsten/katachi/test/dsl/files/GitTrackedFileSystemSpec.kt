package me.tbsten.katachi.test.dsl.files

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.io.File
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.dsl.files.internal.GitTrackedFileSystem

/** Visits every directory and file below [root] through the four operations. */
private fun walkEverything(fileSystem: KatachiFileSystem, root: FsPath) {
    for (child in fileSystem.list(root)) {
        fileSystem.exists(child)
        if (fileSystem.isDirectory(child)) walkEverything(fileSystem, child)
    }
}

class GitTrackedFileSystemSpec : FreeSpec({
    "偽のファイルシステムに被せたフィルタ" - {
        val root = FsPath.of("/repo")
        val delegate = fakeFileSystem(workingDirectory = "/repo") {
            "/repo" {
                "gradlew"()
                ".DS_Store"()
                "build" { "libs" { "app.jar"() } }
                "app" {
                    "build.gradle.kts"()
                    "build" { "classes" { "Main.class"() } }
                    "src/main/kotlin" { "Main.kt"() }
                }
            }
        }
        val fileSystem = GitTrackedFileSystem(
            delegate = delegate,
            root = root,
            trackedPaths = listOf(
                "gradlew",
                "app/build.gradle.kts",
                "app/src/main/kotlin/Main.kt",
            ),
        )

        "git が返したファイルは見える" {
            fileSystem.exists(root / "gradlew") shouldBe true
            fileSystem.exists(root / "app/src/main/kotlin/Main.kt") shouldBe true
        }

        "git が返さなかったファイルは見えない" {
            fileSystem.exists(root / ".DS_Store") shouldBe false
            fileSystem.exists(root / "build/libs/app.jar") shouldBe false
        }

        "配下に見えるファイルが1つも無いディレクトリは見えない" {
            fileSystem.exists(root / "build") shouldBe false
            fileSystem.isDirectory(root / "build") shouldBe false
            fileSystem.exists(root / "app/build") shouldBe false
        }

        "配下に見えるファイルがあるディレクトリは見える" {
            fileSystem.isDirectory(root / "app") shouldBe true
            fileSystem.isDirectory(root / "app/src/main/kotlin") shouldBe true
        }

        "list は見えるものだけを名前順で返す" {
            fileSystem.list(root).map { it.name } shouldContainExactly listOf("app", "gradlew")
            fileSystem.list(root / "app").map { it.name } shouldContainExactly
                listOf("build.gradle.kts", "src")
        }

        "ルート自身は常に見える" {
            fileSystem.isDirectory(root) shouldBe true
        }

        "追跡ファイルの集合はルートで1回読まれるだけで、走査するファイル数によらない" {
            val tracked = CountingPaths(
                listOf("gradlew", "app/build.gradle.kts", "app/src/main/kotlin/Main.kt"),
            )
            val counted = GitTrackedFileSystem(delegate, root, tracked)
            // `git` runs while the set is being read, so reading it once is what "git runs
            // once" means from the outside. Walking every directory below the root must not
            // touch it again, however many files the walk visits.
            walkEverything(counted, root)
            tracked.reads shouldBe 1
        }

        "作業ディレクトリは委譲先のものをそのまま返す" {
            fileSystem.workingDirectory shouldBe delegate.workingDirectory
        }
    }

    "見えるディレクトリの集め方" - {
        val root = FsPath.of("/repo")
        val tracked = listOf(
            "a/b/c/d/Deep.kt",
            "a/b/Shallow.kt",
            "a/e/f/Other.kt",
            "a/b/c/g/Sibling.kt",
            "Top.kt",
        )
        val expectedDirectories = setOf("a", "a/b", "a/b/c", "a/b/c/d", "a/b/c/g", "a/e", "a/e/f")
        // Every ancestor of a tracked file, plus the directories next to them that hold nothing.
        val probes = expectedDirectories + setOf("a/b/c/d/x", "a/b/h", "a/e/f/g", "b", "a/e/b")

        "追跡ファイルがどの順で並んでいても、祖先ディレクトリはすべて見え、それ以外は見えない" {
            for (order in permutations(tracked)) {
                val fileSystem = GitTrackedFileSystem(EveryPathIsADirectory(root), root, order)
                probes.filter { fileSystem.isDirectory(root / it) }.toSet() shouldBe expectedDirectories
            }
        }

        "同じパスが何度報告されても結果は変わらない" {
            val fileSystem = GitTrackedFileSystem(EveryPathIsADirectory(root), root, tracked + tracked.reversed())
            probes.filter { fileSystem.isDirectory(root / it) }.toSet() shouldBe expectedDirectories
        }

        "ルートの外を指すパスはルートの中のディレクトリを増やさない" {
            val fileSystem = GitTrackedFileSystem(
                EveryPathIsADirectory(root),
                root,
                listOf("../outside/deep/File.kt", "a/File.kt"),
            )
            probes.filter { fileSystem.isDirectory(root / it) }.toSet() shouldBe setOf("a")
        }
    }
})

package me.tbsten.katachi.test.dsl.files

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.internal.RealFileSystem

/** `linkTextAt` on the real disk and on the fake, which have to answer the same. */
class SymbolicLinksSpec : FreeSpec({
    val disk = createTempDirectory("katachi-links")
    disk.resolve("real").createDirectories().resolve("File.kt").writeText("")
    Files.createSymbolicLink(disk.resolve("link"), Path.of("real"))
    Files.createSymbolicLink(disk.resolve("broken"), Path.of("../gone"))
    afterSpec { disk.toFile().deleteRecursively() }

    val root = FsPath.of(disk.toString())
    val real = RealFileSystem(disk.toFile())
    val fake = fakeFileSystem(workingDirectory = root.value) {
        root.value {
            "real" { "File.kt"() }
            "link" linkTo "real"
            "broken" linkTo "../gone"
        }
    }

    for ((name, fileSystem) in listOf("実ファイルシステム" to real, "偽のファイルシステム" to fake)) {
        name - {
            "リンクなら、書かれた文字のまま返す。先に何も無くても返す" {
                fileSystem.linkTextAt(root / "link") shouldBe "real"
                fileSystem.linkTextAt(root / "broken") shouldBe "../gone"
            }

            "ファイル・ディレクトリ・何も無い所は null" {
                for (path in listOf("real/File.kt", "real", "nothing")) {
                    withClue(path) { fileSystem.linkTextAt(root / path) shouldBe null }
                }
            }

            "exists はリンクの先を見る" {
                fileSystem.exists(root / "link") shouldBe true
                fileSystem.exists(root / "broken") shouldBe false
            }
        }
    }
})

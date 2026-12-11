package me.tbsten.katachi.test.dsl.files

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.internal.GitProblem
import me.tbsten.katachi.dsl.files.internal.GitTrackedFileSystem
import me.tbsten.katachi.dsl.files.internal.namesBeyond

/** File names whose Unicode normalization or character set differs between git and the file system (KATACHI-433, KATACHI-442). */
class GitTrackedFileNameEncodingSpec : FreeSpec({
    "git とファイルシステムで名前の Unicode 正規化形が違っても、同じ名前は同じファイルとして見える（KATACHI-433）" - {
        val root = FsPath.of("/repo")
        // ビュー and ゴミ箱 in NFC, as macOS's JDK lists them, and in NFD (a voiced kana as its plain kana and U+3099),
        // as git there prints a name Finder or a Mac zip wrote unless core.precomposeunicode is true.
        val nfc = NameSpelling(view = "\u30D3\u30E5\u30FC", trash = "\u30B4\u30DF\u7BB1")
        val nfd = NameSpelling(view = "\u30D2\u3099\u30E5\u30FC", trash = "\u30B3\u3099\u30DF\u7BB1")

        "前提: NFD の綴りは NFC の綴りと別の文字列で、NFC にそろえると同じ名前になる" {
            for ((decomposed, composed) in listOf(nfd.view to nfc.view, nfd.trash to nfc.trash)) {
                (decomposed == composed) shouldBe false
                java.text.Normalizer.normalize(decomposed, java.text.Normalizer.Form.NFC) shouldBe composed
            }
        }

        for ((shape, listed, printed) in listOf(
            Triple("ファイルシステムは NFC、git は NFD（core.precomposeunicode が true でない macOS の形）", nfc, nfd),
            Triple("ファイルシステムは NFD、git は NFC", nfd, nfc),
        )) {
            shape - {
                val delegate = fakeFileSystem(workingDirectory = "/repo") {
                    "/repo" {
                        "gradlew"()
                        listed.view {
                            ".DS_Store"()
                            "Main.kt"()
                            "${listed.trash}.kt"()
                        }
                        "app" {
                            "${listed.trash}.kt"()
                            "build" { "classes" { "Main.class"() } }
                        }
                    }
                }
                val fileSystem = GitTrackedFileSystem(
                    delegate = delegate,
                    root = root,
                    trackedPaths = listOf(
                        "gradlew",
                        "${printed.view}/Main.kt",
                        "${printed.view}/${printed.trash}.kt",
                        "app/${printed.trash}.kt",
                    ),
                )

                "list は git が返したものを、ファイルシステムが返した綴りのまま返す" {
                    fileSystem.list(root).map { it.name } shouldContainExactly listOf("app", "gradlew", listed.view)
                    fileSystem.list(root / listed.view).map { it.name } shouldContainExactly
                        listOf("Main.kt", "${listed.trash}.kt")
                    fileSystem.list(root / "app").map { it.name } shouldContainExactly listOf("${listed.trash}.kt")
                }

                "日本語のディレクトリと、その下の ASCII 名・日本語名のファイルが見える" {
                    fileSystem.isDirectory(root / listed.view) shouldBe true
                    fileSystem.exists(root / listed.view / "Main.kt") shouldBe true
                    fileSystem.exists(root / listed.view / "${listed.trash}.kt") shouldBe true
                    fileSystem.holdsNothingOfTheProject(root / listed.view) shouldBe false
                }

                "ASCII のディレクトリの下の日本語名のファイルが見える" {
                    fileSystem.isDirectory(root / "app") shouldBe true
                    fileSystem.exists(root / "app" / "${listed.trash}.kt") shouldBe true
                }

                "git が返さなかったものは、綴りをそろえても見えないまま" {
                    fileSystem.exists(root / listed.view / ".DS_Store") shouldBe false
                    fileSystem.exists(root / "app/build") shouldBe false
                    fileSystem.isDirectory(root / "app/build") shouldBe false
                    fileSystem.holdsNothingOfTheProject(root / "app/build") shouldBe true
                }
            }
        }

        "ルートのパスに NFD の名前があり、その下が NFC で並んでも、git が返したものは見える" {
            // The root is spelled as the working directory is, not as a listing is, so it need not be NFC like
            // the names below it.
            val nfdRoot = FsPath.of("/${nfd.view}")
            val delegate = fakeFileSystem(workingDirectory = nfdRoot.value) {
                nfdRoot.value {
                    ".DS_Store"()
                    "app" { "${nfc.trash}.kt"() }
                }
            }
            val fileSystem = GitTrackedFileSystem(delegate, nfdRoot, listOf("app/${nfd.trash}.kt"))

            fileSystem.list(nfdRoot).map { it.name } shouldContainExactly listOf("app")
            fileSystem.isDirectory(nfdRoot / "app") shouldBe true
            fileSystem.list(nfdRoot / "app").map { it.name } shouldContainExactly listOf("${nfc.trash}.kt")
        }
    }

    "ファイル名の文字コードが日本語を持てないとき (KATACHI-442)" - {
        "US-ASCII なら ASCII でない名前だけを挙げる" {
            namesBeyond("ANSI_X3.4-1968", listOf("a/Lib.kt", "a/日本語.kt", "b/ok.txt")) shouldContainExactly
                listOf("a/日本語.kt")
        }

        "UTF-8 なら何も挙げない" {
            namesBeyond("UTF-8", listOf("a/日本語.kt")) shouldBe emptyList()
        }

        "JDK が知らない文字コードは判断せず何も挙げない" {
            namesBeyond("no-such-encoding", listOf("a/日本語.kt")) shouldBe emptyList()
            namesBeyond(null, listOf("a/日本語.kt")) shouldBe emptyList()
        }

        "黙って落とさず、LC_ALL=C.UTF-8 を案内して止まる" {
            val problem = GitProblem.UnreadableNames("ANSI_X3.4-1968", listOf("a/日本語.kt"))
            val message = problem.explain("git ls-files", FsPath.of("/work/app"))
            message shouldContain "ANSI_X3.4-1968"
            message shouldContain "a/日本語.kt"
            message shouldContain "LC_ALL=C.UTF-8"
        }
    }
})

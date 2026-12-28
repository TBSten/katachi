package me.tbsten.katachi.test.dsl.files

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import java.nio.file.Files
import me.tbsten.katachi.check.MissingFile
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileSelection
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.KatachiGitUnavailableException
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.files.internal.findProjectRoot
import me.tbsten.katachi.dsl.files.internal.gitTrackedFileSystem
import me.tbsten.katachi.dsl.files.internal.dotGitAtOrAbove
import me.tbsten.katachi.dsl.files.internal.isInsideGitWorkTree

private inline fun withTemporaryDirectory(block: (File) -> Unit) {
    val directory = Files.createTempDirectory("katachi-git").toFile()
    try {
        block(directory)
    } finally {
        directory.deleteRecursively()
    }
}

/** The git filter on this repository itself, FileSelection, and GIT_CEILING_DIRECTORIES (KATACHI-440). */
class GitTrackedRepositorySpec : FreeSpec({
    "このリポジトリ自身に対して git フィルタが効く" - {
        val delegate = RealFileSystem()
        val projectRoot = findProjectRoot(delegate)
        val root = projectRoot.path

        "ルートが git の work tree の中にあると判定される" {
            isInsideGitWorkTree(root) shouldBe true
        }

        "追跡中のファイルは見える" {
            val fileSystem = gitTrackedFileSystem(delegate, root)
            fileSystem.exists(root / "settings.gradle.kts") shouldBe true
            fileSystem.exists(root / "katachi/build.gradle.kts") shouldBe true
            fileSystem.isDirectory(root / "katachi/src/main/kotlin") shouldBe true
        }

        "git が無視するものは見えない" {
            val fileSystem = gitTrackedFileSystem(delegate, root)
            val names = fileSystem.list(root).map { it.name }
            names shouldNotContain ".git"
            names shouldNotContain ".local"
            names shouldNotContain "build"
            names shouldNotContain "local.properties"
            names shouldContainExactly names.sorted()
            fileSystem.exists(root / ".local") shouldBe false
        }

        "ignore 対象の中で追跡しているファイルは見える" {
            // This repository's `.gitignore` says `.idea/*` and then takes `dictionaries/project.xml`,
            // `.name`, `icon.svg` and `icon_dark.svg` back. `--cached` reports them, so the filter shows
            // them — and nothing else below `.idea`.
            val fileSystem = gitTrackedFileSystem(delegate, root)
            fileSystem.exists(root / ".idea/dictionaries/project.xml") shouldBe true
            fileSystem.list(root / ".idea").map { it.name } shouldContainExactlyInAnyOrder
                listOf(".name", "dictionaries", "icon.svg", "icon_dark.svg")
        }

        "フィルタなしなら同じツリーに無視されるものが見える" {
            // `.git` であって `.local` ではない。`.local/` は .gitignore 済みで**コミットされない**
            // ので、clone したてのチェックアウトや新しい worktree には存在しない。実際にここは
            // `:katachi-konsist:test` が fixture 用に `.local/tmp/` を作るかどうか、つまり
            // どちらのモジュールのテストが先に走ったかで結果が変わっていた。
            // `.git` なら必ずある（worktree ではディレクトリではなくファイルだが、どちらでも
            // `exists` は true）。すぐ上のケースがフィルタ越しには見えないことを pin している。
            delegate.exists(root / ".git") shouldBe true
        }
    }

    "FileSelection が挙動を決める" - {
        "wholeTree() は委譲先をそのまま使う" {
            val delegate = RealFileSystem()
            val projectRoot = findProjectRoot(delegate)
            val fileSystem = FileSelection.WholeTree.fileSystemFor(delegate, projectRoot)
            // 上と同じ理由で `.git`。`.local/` の有無はテストの実行順で変わる。
            fileSystem.exists(projectRoot.path / ".git") shouldBe true
        }

        "git の work tree の外では gitTracked() が全走査に落ちる" {
            // The root exists only in the fake tree, so there is no repository on the disk for
            // git to answer about, and the selection falls back instead of failing.
            val delegate = fakeFileSystem(workingDirectory = "/katachi-no-such-repo") {
                "/katachi-no-such-repo" {
                    "gradlew"()
                    "untracked.txt"()
                }
            }
            val projectRoot = findProjectRoot(delegate)

            val fileSystem = FileSelection.GitTracked.fileSystemFor(delegate, projectRoot)
            fileSystem.exists(FsPath.of("/katachi-no-such-repo/untracked.txt")) shouldBe true
        }

        ".git が直下に無くても、work tree の中なら gitTracked() が効く" {
            // The samples of this repository are exactly this shape: `sample/jvm` holds a
            // `gradlew` and is the project root, while `.git` sits two directories above.
            // Deciding by the presence of `.git` at the root would silently walk the whole
            // tree here, and `build/` would start showing up as violations.
            val delegate = RealFileSystem()
            val projectRoot = findProjectRoot(delegate)

            val sampleRoot = projectRoot.path / "sample" / "jvm"
            isInsideGitWorkTree(sampleRoot) shouldBe true

            val fileSystem = gitTrackedFileSystem(delegate, sampleRoot)
            fileSystem.exists(sampleRoot / "settings.gradle.kts") shouldBe true
            fileSystem.exists(sampleRoot / "build") shouldBe false
        }
    }

    "git が無視している実在のファイルを Role が宣言しているとき、MissingFile は「作られていない」と言わない" {
        withTemporaryDirectory { directory ->
            ProcessBuilder("git", "init", "-q").directory(directory).start().waitFor()
            File(directory, ".gitignore").writeText("local.properties\n")
            File(directory, "gradlew").writeText("")
            File(directory, "local.properties").writeText("sdk.dir=/x\n")
            val definition = architecture {
                "Wrapper".role { layout { "gradlew".file() } }
                "LocalProps".role { layout { "local.properties".file() } }
            }

            val missing = definition.validate(RealFileSystem(directory))
                .filterIsInstance<MissingFile>()
            val text = missing.report()

            text shouldContain "The file is on the disk, but the check does not see it"
            text shouldContain "files = gitTracked()"
            text shouldContain "`!local.properties` in .gitignore"
            text shouldContain "files = wholeTree()"
            text shouldNotContain "No file has been created yet"
        }
    }

    "git が 1 件も返さないのに中身があるときは、緑にせず止まる（外側のリポジトリが無視している場所のプロジェクト）" - {
        "外側の .gitignore が無視する場所のプロジェクトは、原因を名指しして失敗する" {
            withTemporaryDirectory { directory ->
                val outer = File(directory, "outer").also { it.mkdirs() }
                ProcessBuilder("git", "init", "-q").directory(outer).start().waitFor()
                File(outer, ".gitignore").writeText("ignored/\n")
                val project = File(outer, "ignored/project").also { it.mkdirs() }
                File(project, "gradlew").writeText("")
                val root = FsPath.of(project.canonicalPath)

                isInsideGitWorkTree(root) shouldBe true
                val failure = shouldThrow<KatachiGitUnavailableException> {
                    gitTrackedFileSystem(RealFileSystem(), root)
                }
                failure.message!! shouldContain "lists no file"
                failure.message!! shouldContain "1 entry besides `.git`"
                failure.message!! shouldContain "git check-ignore -v ."
                failure.message!! shouldContain "wholeTree()"
            }
        }

        "中身が .git だけの新しいリポジトリは、何も無いので止めない" {
            withTemporaryDirectory { directory ->
                ProcessBuilder("git", "init", "-q").directory(directory).start().waitFor()

                gitTrackedFileSystem(RealFileSystem(), FsPath.of(directory.canonicalPath))
            }
        }
    }

    "GIT_CEILING_DIRECTORIES で git が上へ探さない場所では、その上の .git を「リポジトリがある」とみなさない（KATACHI-440）" - {
        "天井に指した場所とその上の .git は数えず、根そのものの .git は数える" {
            withTemporaryDirectory { directory ->
                val outer = File(directory, "outer").also { File(it, ".git").mkdirs() }
                val project = File(outer, "project").also { it.mkdirs() }

                dotGitAtOrAbove(FsPath.of(project.path), "") shouldBe FsPath.of("${outer.path}/.git")
                dotGitAtOrAbove(FsPath.of(project.path), outer.path) shouldBe null
                dotGitAtOrAbove(FsPath.of(project.path), "/nonexistent:${outer.path}") shouldBe null
                File(project, ".git").mkdirs()
                dotGitAtOrAbove(FsPath.of(project.path), outer.path) shouldBe FsPath.of("${project.path}/.git")
            }
        }
    }
})

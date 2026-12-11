package me.tbsten.katachi.test.dsl.files

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import java.io.File
import java.io.IOException
import java.nio.file.Files
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileSelection
import me.tbsten.katachi.dsl.KatachiGitUnavailableException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.internal.GitProblem
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.files.internal.findProjectRoot
import me.tbsten.katachi.dsl.files.internal.isInsideGitWorkTree
import me.tbsten.katachi.internal.fileUri

private const val GIT_REQUIRED: String =
    "With a .git at the project root or above it, katachi takes the project's files from git, and does not " +
        "fall back to every file on disk: that would check build output and ignored files too, and give other " +
        "results than a run where git works."

private const val WHOLE_TREE_FIX: String =
    "or set `files = wholeTree()` in `architecture { }` to check every file on disk instead."

/** What git prints for a repository whose owner is not the user running it (dubious ownership). */
private fun dubiousOwnership(repository: File): List<String> = listOf(
    "fatal: detected dubious ownership in repository at '${repository.path}'",
    "To add an exception for this directory, call:",
    "",
    "\tgit config --global --add safe.directory ${repository.path}",
)

private inline fun withTemporaryDirectory(block: (File) -> Unit) {
    val directory = Files.createTempDirectory("katachi-git").toFile()
    try {
        block(directory)
    } finally {
        directory.deleteRecursively()
    }
}

/** When a .git is there but git cannot answer: stopping instead of walking everything, and the message (KATACHI-422). */
class GitUnavailableSpec : FreeSpec({
    "根やその上に .git があるのに git が答えられなければ、全走査に落ちずに止まる（KATACHI-422）" - {
        "git が dubious ownership で断ると、git の文面を添えて止まる" {
            withTemporaryDirectory { directory ->
                val project = File(directory, "project").also { File(it, ".git").mkdirs() }
                val git = fakeGit(directory, exitCode = 128, stderr = dubiousOwnership(project))

                val failure = shouldThrow<KatachiGitUnavailableException> {
                    isInsideGitWorkTree(FsPath.of(project.path), git)
                }

                failure.command shouldBe "$git rev-parse --is-inside-work-tree"
                failure.problem.shouldBeInstanceOf<GitProblem.Failed>().dotGit shouldBe FsPath.of("${project.path}/.git")
                val message = failure.message.orEmpty()
                message.lines().first() shouldBe "`$git rev-parse --is-inside-work-tree` in ${fileUri(project.path)} " +
                    "exited with 128, although ${fileUri("${project.path}/.git")} exists."
                message shouldContain "git said:\n  fatal: detected dubious ownership in repository at '${project.path}'\n"
                message shouldContain "\n  \tgit config --global --add safe.directory ${project.path}\n"
                message.lines().last() shouldBe "Fix what git reports, $WHOLE_TREE_FIX"
            }
        }

        "根より上の .git でも止まり、その .git を指す" {
            withTemporaryDirectory { directory ->
                val repository = File(directory, "repository").also { File(it, ".git").mkdirs() }
                val project = File(repository, "app").also { it.mkdirs() }
                val git = fakeGit(directory, exitCode = 128, stderr = dubiousOwnership(repository))

                val failure = shouldThrow<KatachiGitUnavailableException> {
                    isInsideGitWorkTree(FsPath.of(project.path), git)
                }

                failure.problem.shouldBeInstanceOf<GitProblem.Failed>().dotGit shouldBe
                    FsPath.of("${repository.path}/.git")
            }
        }

        "git を起動できなければ、git を入れるか wholeTree() にするよう言って止まる" {
            withTemporaryDirectory { directory ->
                val project = File(directory, "project").also { File(it, ".git").mkdirs() }
                val git = File(directory, "no-such-git").path

                val failure = shouldThrow<KatachiGitUnavailableException> {
                    isInsideGitWorkTree(FsPath.of(project.path), git)
                }

                failure.problem.shouldBeInstanceOf<GitProblem.CannotStart>().dotGit shouldBe
                    FsPath.of("${project.path}/.git")
                failure.cause.shouldBeInstanceOf<IOException>()
                failure.message.orEmpty().lines().last() shouldBe
                    "Install git, or put it on the PATH the check runs with; $WHOLE_TREE_FIX"
            }
        }

        "worktree の .git が指す先が消えていれば、本物の git の文面を添えて validate() が止まる" {
            withTemporaryDirectory { directory ->
                val project = File(directory, "feature").also { it.mkdirs() }
                val missing = File(directory, "moved-away/.git/worktrees/feature")
                File(project, ".git").writeText("gitdir: ${missing.path}\n")

                // git の文面は版で違いうる（手元の git 2.43 の文面で書いた期待が、CI の git 2.56 では一致しなかった）ので、
                // 同じ git に同じ場所で聞いた答えが、そのまま字下げして報告に入っていることを見る
                val gitSaid = gitStderr(project, "rev-parse", "--is-inside-work-tree")

                val failure = shouldThrow<KatachiGitUnavailableException> {
                    architecture { }.validate(RealFileSystem(project))
                }

                gitSaid.shouldNotBeEmpty()
                gitSaid.forEach { line -> failure.message shouldContain "  $line" }
            }
        }

        "どこにも .git が無ければ、git が失敗しても起動できなくても全走査のまま" {
            withTemporaryDirectory { directory ->
                val project = File(directory, "project").also { it.mkdirs() }
                File(project, "gradlew").writeText("")
                val root = FsPath.of(project.path)
                val delegate = RealFileSystem(project)

                FileSelection.GitTracked.fileSystemFor(delegate, findProjectRoot(delegate)) shouldBeSameInstanceAs delegate
                isInsideGitWorkTree(root, fakeGit(directory, exitCode = 128, stderr = dubiousOwnership(project))) shouldBe false
                isInsideGitWorkTree(root, File(directory, "no-such-git").path) shouldBe false
            }
        }
    }

    "git が答えられなかったときの文面" - {
        "実行した場所は file URI で出る" {
            val root = FsPath.of("/repo")
            GitProblem.CannotStart().explain("git ls-files", root) shouldStartWith
                "Cannot run `git ls-files` in file:///repo. "
            GitProblem.TimedOut(60).explain("git ls-files", root) shouldBe
                "`git ls-files` in file:///repo did not finish within 60 seconds."
            GitProblem.Failed(128, "fatal").explain("git ls-files", root) shouldBe
                "`git ls-files` in file:///repo exited with 128: fatal"
        }

        "根の上に .git があって git を起動できないときは、.git の場所と直し方を言う" {
            GitProblem.CannotStart(FsPath.of("/repo/.git"))
                .explain("git rev-parse --is-inside-work-tree", FsPath.of("/repo/app")) shouldBe """
                    Cannot run `git rev-parse --is-inside-work-tree` in file:///repo/app , although file:///repo/.git exists.
                    $GIT_REQUIRED
                    Install git, or put it on the PATH the check runs with; $WHOLE_TREE_FIX
                """.trimIndent()
        }

        "git が .git を断ったときは、git の出力を字下げして添える" {
            GitProblem.Failed(128, "fatal: not a git repository: /moved/.git/worktrees/app", FsPath.of("/repo/.git"))
                .explain("git rev-parse --is-inside-work-tree", FsPath.of("/repo")) shouldBe """
                    `git rev-parse --is-inside-work-tree` in file:///repo exited with 128, although file:///repo/.git exists.
                    git said:
                      fatal: not a git repository: /moved/.git/worktrees/app
                    $GIT_REQUIRED
                    Fix what git reports, $WHOLE_TREE_FIX
                """.trimIndent()
        }

        "git が何も言わずに失敗したときは、自分で走らせて確かめるよう言う" {
            GitProblem.Failed(1, "", FsPath.of("/repo/.git"))
                .explain("git rev-parse --is-inside-work-tree", FsPath.of("/repo"))
                .lines().drop(1) shouldBe listOf(
                GIT_REQUIRED,
                "Run `git rev-parse --is-inside-work-tree` there to see why, $WHOLE_TREE_FIX",
            )
        }
    }
})

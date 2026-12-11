package me.tbsten.katachi.test.dsl.files

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import java.io.File
import java.nio.file.Files
import me.tbsten.katachi.dsl.files.internal.withGitWorkTree

/** From a git hook's GIT_DIR (a linked worktree's gitdir), the work tree is added as GIT_WORK_TREE. */
class GitHookWorktreeSpec : FreeSpec({
    "git のフックの GIT_DIR（linked worktree の gitdir）から、作業ツリーを GIT_WORK_TREE に足す" {
        val base = Files.createTempDirectory("katachi-hook").toFile()
        try {
            val gitDir = File(base, "main/.git/worktrees/wt").apply { mkdirs() }
            File(gitDir, "gitdir").writeText("${base.path}/wt/.git\n")
            val builder = ProcessBuilder("true")
            builder.environment()["GIT_DIR"] = gitDir.path
            builder.environment().remove("GIT_WORK_TREE")

            builder.withGitWorkTree().environment()["GIT_WORK_TREE"] shouldBe "${base.path}/wt"

            builder.environment()["GIT_WORK_TREE"] = "/elsewhere"
            builder.withGitWorkTree().environment()["GIT_WORK_TREE"] shouldBe "/elsewhere"

            // The main work tree's .git has no `gitdir` file: nothing to add.
            val plain = ProcessBuilder("true")
            plain.environment()["GIT_DIR"] = File(base, "main/.git").path
            plain.environment().remove("GIT_WORK_TREE")
            plain.withGitWorkTree().environment()["GIT_WORK_TREE"] shouldBe null
        } finally {
            base.deleteRecursively()
        }
    }
})

package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText

/** Finding the working directory from another git worktree. */
class WorkdirWorktreeSpec : FreeSpec({
    "別の作業ツリー（git worktree）から" - {
        "lint は記録したメインではなく、いまいる作業ツリーの定義を読み、そう警告する" {
            val repo = WorktreeFixture(definitionInMain = false)

            val run = repo.runFromWorktree("lint")

            run.status shouldBe 0
            run.err shouldContain "別の作業ツリー（git worktree）です"
            run.err shouldContain repo.worktree.toString()
        }

        "git worktree add で作った本物の作業ツリーでも同じ" {
            val main = createTempDirectory("katachi-real-main-")
            git(main, "init", "-q")
            definitionProject(main, withDefinition = true)
            // git keeps no empty directory, so commit something for the work tree to be made from.
            main.resolve("settings.gradle.kts").writeText("")
            git(main, "add", ".")
            git(main, "commit", "-q", "-m", "init")
            val worktree = main.resolveSibling(main.fileName.toString() + "-wt")
            git(main, "worktree", "add", "-q", worktree.toString())
            // git keeps no empty directory, so the definition directory has to be made again in the new work tree.
            worktree.resolve("architecture-test/src/test/kotlin").createDirectories()
            val workdir = main.resolve(".local/install-katachi")
            workdir.resolve("tmp").createDirectories()
            workdir.resolve("check-list.html").writeText(checkListHtml("""{"meta": {"projectRoot": "$main"}, "steps": []}""", "ja"))

            val run = runWithDefinition(worktree, listOf("lint"), mapOf("PATH" to System.getenv("PATH"), "KATACHI_WORKDIR" to workdir.toString()))

            run.status shouldBe 0
            run.err shouldContain "別の作業ツリー（git worktree）です"
        }

        "警告は 1 回だけ出す" {
            val repo = WorktreeFixture()

            val run = repo.runFromWorktree("lint")

            run.err.split("別の作業ツリー").size shouldBe 2
        }

        "プロジェクトがリポジトリの下の階層なら、作業ツリーの同じ階層を検査する" {
            val repo = WorktreeFixture(projectDir = "apps/android")

            val run = repo.runFromWorktree("lint")

            run.status shouldBe 0
            run.err shouldContain repo.worktree.resolve("apps/android").toString()
        }

        "lint もいまいる作業ツリーの定義を読む" {
            val repo = WorktreeFixture(definitionInMain = false)

            val run = repo.runFromWorktree("lint")

            run.err shouldNotContain "定義のディレクトリがありません"
            run.err shouldContain "別の作業ツリー（git worktree）です"
        }

        "メインの作業ツリーの中から走らせれば、これまでどおり記録した場所を検査する" {
            val repo = WorktreeFixture()

            val run = runWithDefinition(repo.main, listOf("lint"), repo.env())

            run.status shouldBe 0
            run.err shouldNotContain "別の作業ツリー"
        }

        "別のリポジトリから走らせたときは、記録した場所を検査する" {
            val repo = WorktreeFixture()
            val other = createTempDirectory("katachi-other-repo-")
            other.resolve(".git").createDirectories()

            val run = runWithDefinition(other, listOf("lint"), repo.env())

            run.status shouldBe 0
            run.err shouldNotContain "別の作業ツリー"
        }
    }
})

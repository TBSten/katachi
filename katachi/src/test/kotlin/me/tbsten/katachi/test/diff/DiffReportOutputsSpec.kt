package me.tbsten.katachi.test.diff

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.nio.file.Files
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.diff.KatachiDiffReportNothingToWriteException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.processor.internal.process

/** Which files katachiDiff writes for each format, and what the Markdown and the HTML hold. */
@OptIn(ExperimentalKatachiApi::class)
class DiffReportOutputsSpec : FreeSpec({
    val arch = architecture {
        files = wholeTree()
        "Presentation".group {
            "ViewModel".role { layout { "app" / "**" / "*ViewModel.kt".file() } }
            "Screen".role { layout { "app" / "**" / "*Screen.kt".file() } }
        }
        "Domain".group {
            "UseCase".role { layout { "domain" / "*UseCase.kt".file() } }
        }
        "Root".role { layout { "gradlew".file(); ".gitignore".file() } }
    }

    "Markdown は要約と role の無いファイルの 2 つに分け、要約から相対リンクで辿れる。role ごとのファイルの一覧は書かない" {
        withRepository { repo ->
            repo.commit("initial")
            repo.write("app/home/HomeViewModel.kt", "a\n")
            repo.write("notes.txt", "a\n")
            repo.commit("change")

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val summary = out.resolve("diff-report.md").readText()
            summary shouldContain "| Role | Importance | Diff&nbsp;lines | Files |"
            summary shouldContain "GitHub links and `git diff` commands per file: [Files in no role](diff-report.files-in-no-role.md)"
            summary shouldNotContain "Files by role"
            // The table goes down to the files, like the HTML; the commands stay in the listings.
            summary shouldContain "| &nbsp;&nbsp;└ ViewModel | ${squares("🟨", 1)} | +1&nbsp;-0 | 1 |\n" +
                "| &nbsp;&nbsp;&nbsp;&nbsp;└ `…/home/HomeViewModel.kt` _(added)_ | ${squares("🟨", 1)} | +1&nbsp;-0 | |"
            summary shouldContain "| **(no role)** | | +1&nbsp;-0 | 1 |\n| &nbsp;&nbsp;└ `notes.txt` _(added)_ | ${squares("🟨", 1)} | +1&nbsp;-0 | |"
            summary shouldNotContain "git diff "
            out.resolve("diff-report.files-by-role.md").exists() shouldBe false
            val noRole = out.resolve("diff-report.files-in-no-role.md").readText()
            noRole shouldContain "_Run the `git diff` commands from the repository root._"
            noRole shouldContain "`notes.txt`"

            // A later run with nothing in no role removes the listing the earlier run left.
            repo.git("rm", "-q", "notes.txt")
            repo.commit("drop notes")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~2", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()
            out.resolve("diff-report.files-in-no-role.md").exists() shouldBe false
            out.resolve("diff-report.md").readText() shouldNotContain "Files in no role"
        }
    }

    "Markdown の出力先の名前から一覧のファイル名を決め、html=false なら HTML は書かない" {
        withRepository { repo ->
            repo.commit("initial")
            repo.write("app/home/HomeViewModel.kt", "a\n")
            repo.write("notes.txt", "a\n")
            repo.commit("change")

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", html = false, markdownOutputFile = out.resolve("review.md").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            out.list().orEmpty().sorted() shouldBe listOf("review.files-in-no-role.md", "review.md")
            out.resolve("review.md").readText() shouldContain "[Files in no role](review.files-in-no-role.md)"
            out.resolve("review.files-in-no-role.md").readText() shouldContain "Back to the [summary](review.md)."
        }
    }

    "4 つの形式をすべて false にすると、何も書かずに失敗する" {
        withRepository { repo ->
            repo.commit("initial")
            val failure = arch.process(
                DiffReport,
                DiffReport.Args(markdown = false, html = false, json = false, yaml = false),
                RealFileSystem(repo.dir),
            ).exceptionOrNull()
            (failure is KatachiDiffReportNothingToWriteException) shouldBe true
            failure?.message.orEmpty() shouldContain "markdown=false, html=false, json=false and yaml=false"
        }
    }

    "HTML にはコミットごとの行数を埋め込み、作業ツリーまでなら作業ツリーも 1 つのコミットとして並べる" {
        withRepository { repo ->
            repo.commit("initial")
            repo.write("app/home/HomeViewModel.kt", "a\n")
            repo.commit("first")
            repo.write("app/home/HomeViewModel.kt", "a\nb\nc\n")
            repo.commit("second")
            repo.write("domain/GetUserUseCase.kt", "a\nb\n")
            repo.commit("third")
            repo.write("notes.txt", "a\n")
            val shorts = repo.git("log", "--reverse", "--format=%h", "HEAD~3..HEAD").lines().filter { it.isNotBlank() }

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~3", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val html = out.resolve("diff-report.html").readText()
            shorts.size shouldBe 3
            for ((index, short) in shorts.withIndex()) {
                html shouldContain "\"short\":\"$short\""
                html shouldContain "data-commit=\"$short\""
                index shouldBe shorts.indexOf(short)
            }
            html shouldContain "\"subject\":\"second\""
            // Per commit, per file: [commit index, added, deleted, binary, status].
            html shouldContain "\"app/home/HomeViewModel.kt\":[[0,1,0,0,\"A\"],[1,2,0,0,\"M\"]]"
            html shouldContain "\"domain/GetUserUseCase.kt\":[[2,2,0,0,\"A\"]]"
            // The uncommitted changes come last, as their own entry.
            html shouldContain "\"short\":\"worktree\""
            html shouldContain "\"notes.txt\":[[3,1,0,0,\"U\"]]"
            html shouldContain "<span data-stat=\"selected\">4</span> of 4"
            // Every commit starts selected, so the panel starts closed.
            html shouldContain "<details class=\"commits\"><summary>"
        }
    }
})

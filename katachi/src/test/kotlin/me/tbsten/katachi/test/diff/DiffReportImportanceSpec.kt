package me.tbsten.katachi.test.diff

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.diff.KatachiInvalidFullImportanceLinesException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.processor.internal.process

/** Importance against fullImportanceLines, and the files maxFiles keeps in the list. */
@OptIn(ExperimentalKatachiApi::class)
class DiffReportImportanceSpec : FreeSpec({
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

    "Importance は基準値に対する比を 5 段階に分け、段階の数だけ色マスを並べる" {
        withRepository { repo ->
            repo.commit("initial")
            for (lines in 1..5) repo.write("app/f$lines/F${lines}ViewModel.kt", "a\n".repeat(lines))
            repo.commit("change")

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path, fullImportanceLines = 5),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val summary = out.resolve("diff-report.md").readText()
            // Level n is n squares: 1 line of 5 is level 1, 5 lines of 5 is level 5.
            val expectedSquares = listOf(squares("🟨", 1), squares("🟨", 2), squares("🟧", 3), squares("🟧", 4), squares("🟥", 5))
            for ((index, expected) in expectedSquares.withIndex()) {
                val lines = index + 1
                summary shouldContain "└ `…/f$lines/F${lines}ViewModel.kt` _(added)_ | $expected | +$lines&nbsp;-0 | |"
            }
            // 15 lines are past the scale of 5: the role is cut at the top level, not drawn longer.
            summary shouldContain "└ ViewModel | ${squares("🟥", 5)} | +15&nbsp;-0 | 5 |"
            summary shouldContain "_Importance: diff lines × weight, out of 5 (${squares("🟥", 5)} at 5 or more)._"
            out.resolve("diff-report.html").readText() shouldContain "data-full-importance=\"5\""
        }
    }

    "Importance は変更全体の大きさに引きずられず、既定の基準値 400 行に対して測る" {
        withRepository { repo ->
            repo.commit("initial")
            repo.write("app/small/SmallViewModel.kt", "a\n")
            repo.write("app/large/LargeViewModel.kt", "a\n".repeat(200))
            repo.commit("change")

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val summary = out.resolve("diff-report.md").readText()
            // The largest row is 201 of 400 lines, so nothing reaches the top level.
            summary shouldContain "└ ViewModel | ${squares("🟧", 3)} | +201&nbsp;-0 | 2 |"
            summary shouldContain "└ `…/large/LargeViewModel.kt` _(added)_ | ${squares("🟧", 3)} | +200&nbsp;-0 | |"
            summary shouldContain "└ `…/small/SmallViewModel.kt` _(added)_ | ${squares("🟨", 1)} | +1&nbsp;-0 | |"
            summary shouldNotContain "🟥🟥"
            val html = out.resolve("diff-report.html").readText()
            html shouldContain "data-full-importance=\"400\""
            html shouldContain "Importance is full at 400 diff lines or more"
        }
    }

    "fullImportanceLines が 0 以下なら、git を読む前に失敗する" {
        withRepository { repo ->
            repo.commit("initial")
            val failure = arch.process(
                DiffReport,
                DiffReport.Args(before = "no-such-ref", fullImportanceLines = 0),
                RealFileSystem(repo.dir),
            ).exceptionOrNull()
            (failure is KatachiInvalidFullImportanceLinesException) shouldBe true
            failure?.message.orEmpty() shouldContain "Invalid fullImportanceLines 0"
        }
    }

    "maxFiles を超えると一覧だけを差分の多いファイルに絞り、要約の数は全ファイルで数える" {
        withRepository { repo ->
            repo.commit("initial")
            repo.write("app/home/HomeViewModel.kt", "a\nb\nc\nd\n")
            repo.write("app/mypage/MyPageViewModel.kt", "a\nb\n")
            repo.write("app/other/OtherViewModel.kt", "a\n")
            repo.write("notes.txt", "a\n")
            repo.commit("change")

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path, maxFiles = 2),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val markdown = allMarkdown(out)
            markdown shouldContain "4 files changed, +8 -0. 1 of 4 roles touched, 1 file in no role."
            markdown shouldContain "Showing 2 of 4 files (maxFiles=2). Raise maxFiles to see all."
            markdown shouldContain "└ ViewModel | ${squares("🟨", 1)} | +7&nbsp;-0 | 3 |"
            markdown shouldContain "`…/home/HomeViewModel.kt`"
            markdown shouldContain "`…/mypage/MyPageViewModel.kt`"
            markdown shouldNotContain "OtherViewModel.kt"
            markdown shouldNotContain "`notes.txt`"
            // Once under the role and once under (no role) in the summary table, and once in the no-role listing.
            markdown.split("…and 1 more file").size shouldBe 4
            val html = out.resolve("diff-report.html").readText()
            html shouldContain "Showing <span data-stat=\"shown\">2</span> of <span data-stat=\"limit-total\">4</span> files (maxFiles=2)"
            // Every file has a row so a commit selection can re-rank them; the ones cut start hidden.
            html shouldContain "class=\"file limited\""
            html shouldContain "data-key=\"file:app/other/OtherViewModel.kt\""
            html shouldContain "…and 1 more file"
        }
    }

    "maxFiles が 0 なら全ファイルを出す" {
        withRepository { repo ->
            repo.commit("initial")
            repo.write("app/home/HomeViewModel.kt", "a\nb\n")
            repo.write("app/mypage/MyPageViewModel.kt", "a\n")
            repo.commit("change")

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path, maxFiles = 0),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val markdown = allMarkdown(out)
            markdown shouldContain "HomeViewModel.kt"
            markdown shouldContain "MyPageViewModel.kt"
            markdown shouldNotContain "Showing"
            markdown shouldNotContain "more file"
        }
    }
})

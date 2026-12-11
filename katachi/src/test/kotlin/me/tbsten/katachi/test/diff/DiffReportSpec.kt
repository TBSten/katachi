package me.tbsten.katachi.test.diff

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.nio.file.Files
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.processor.internal.process

/** How katachiDiff sorts the changed files: by Role, with the files no Role owns opened on their own. */
@OptIn(ExperimentalKatachiApi::class)
class DiffReportSpec : FreeSpec({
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

    "変更されたファイルが role ごとに振り分けられ、変更のない group は閉じた側に出る" {
        withRepository { repo ->
            repo.write("app/home/HomeViewModel.kt", "class HomeViewModel\n")
            repo.write("app/home/HomeScreen.kt", "fun HomeScreen() {}\n")
            repo.write("domain/GetUserUseCase.kt", "class GetUserUseCase\n")
            repo.commit("initial")
            repo.write("app/home/HomeViewModel.kt", "class HomeViewModel {\n    val a = 1\n    val b = 2\n}\n")
            repo.write("app/mypage/MyPageViewModel.kt", "class MyPageViewModel\n")
            repo.write("notes.txt", "no role\n")
            repo.commit("change")

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val markdown = allMarkdown(out)
            markdown shouldContain "| **Presentation** |"
            markdown shouldContain "└ ViewModel |"
            markdown shouldContain "`…/home/HomeViewModel.kt`"
            markdown shouldContain "`…/mypage/MyPageViewModel.kt` _(added)_"
            // Every unchanged role once, under its groups, unchanged roles of a changed group included.
            markdown shouldContain "<details><summary>Unchanged (3 roles)</summary>\n\n" +
                "- Root\n- **Presentation**\n  - Screen\n- **Domain**\n  - UseCase\n\n</details>"
            markdown shouldContain "<b>No role</b> 1 file"
            // The files of a role are in the summary's table alone, with no listing of them.
            markdown shouldNotContain "Files by role"
            markdown shouldNotContain "<b>Presentation.ViewModel</b>"
            // An unchanged role inside a changed group is left out of the table.
            markdown shouldNotContain "└ Screen"
            val html = out.resolve("diff-report.html").readText()
            html shouldContain "HomeViewModel.kt"
            // Like the Markdown: the table holds only what changed, the rest is a folded role tree.
            html shouldNotContain "data-changed=\"false\""
            html shouldNotContain "show unchanged"
            // Rows carry their qualified name, so a link with the view in its hash survives a regenerated report.
            html shouldContain "data-key=\"Presentation.ViewModel\""
            html shouldContain "data-key=\"no-role\""
            // Every row and section has a link button that copies an anchor to it.
            html shouldContain "data-key=\"file:app/home/HomeViewModel.kt\""
            html shouldContain "data-anchor=\"file:app/home/HomeViewModel.kt\""
            html shouldContain "data-anchor=\"Presentation.ViewModel\""
            html shouldContain "data-anchor=\"summary\""
            html shouldContain "data-anchor=\"unchanged\""
            html shouldContain "data-action=\"copy-link\""
            // The toolbar filters rows by path or role, or down to the warnings.
            html shouldContain "data-control=\"search\""
            html shouldContain "data-control=\"warnings\""
            // A flex td stops being a table cell, and the row's background and borders come apart from it.
            html shouldNotContain "td.links { display: flex"
            // The no-role group is kept last whatever the sort.
            html shouldContain "isNoRole(x) - isNoRole(y)"
            html shouldContain "<span class=\"title\">Unchanged</span><span class=\"count\" data-stat=\"unchanged\">3 roles</span>"
            // Changed roles are in the tree too, hidden, so a narrower commit selection can show them.
            html shouldContain "<div class=\"unchanged-grid\"><div data-column=\"Root\"><div class=\"group-name\" data-key=\"Root\">Root</div></div>" +
                "<div data-column=\"Presentation\"><div class=\"group-name\" data-key=\"Presentation\">Presentation</div>" +
                "<ul><li class=\"changed\" data-key=\"Presentation.ViewModel\">└ ViewModel</li>" +
                "<li data-key=\"Presentation.Screen\">└ Screen</li></ul></div>" +
                "<div data-column=\"Domain\"><div class=\"group-name\" data-key=\"Domain\">Domain</div>" +
                "<ul><li data-key=\"Domain.UseCase\">└ UseCase</li></ul></div></div>"
        }
    }

    "どの role にも当たらない変更だけなら、空の表ではなくその旨と role の無いファイルを開いて出す" {
        withRepository { repo ->
            repo.commit("initial")
            repo.write("notes.txt", "no role\n")
            repo.commit("change")

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val markdown = allMarkdown(out)
            markdown shouldContain "0 of 4 roles touched, 1 file in no role."
            markdown shouldContain "No role was touched by this change."
            // A file no role allows fails the architecture test, so both outputs warn about it.
            markdown shouldContain "> [!WARNING]\n> 1 file is in no role: no layout { } allows it, " +
                "so the architecture test will fail on it."
            out.resolve("diff-report.html").readText() shouldContain
                "1 file no layout { } allows. The architecture test will fail on it."
            // The table still ends at the file, under the (no role) node.
            markdown shouldContain "| **(no role)** | | +1&nbsp;-0 | 1 |\n| &nbsp;&nbsp;└ `notes.txt` _(added)_ | ${squares("🟨", 1)} | +1&nbsp;-0 | |"
            out.resolve("diff-report.files-by-role.md").exists() shouldBe false
            markdown shouldContain "# Files in no role: HEAD~1"
            markdown shouldContain "<details open><summary><b>No role</b> 1 file</summary>"
            out.resolve("diff-report.html").readText() shouldNotContain "data-collapsed-default"
            out.resolve("diff-report.html").readText() shouldContain "<div class=\"ignored-stat\" hidden>"
        }
    }
})

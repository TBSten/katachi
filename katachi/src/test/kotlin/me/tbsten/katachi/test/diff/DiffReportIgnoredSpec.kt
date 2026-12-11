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

/** Changes under an ignore()d directory: counted as ignored, not as no role, and never warned about. */
@OptIn(ExperimentalKatachiApi::class)
class DiffReportIgnoredSpec : FreeSpec({
    val ignoringArch = architecture {
        files = wholeTree()
        "UseCase".role { layout { "domain" / "*UseCase.kt".file() } }
        "Root".role {
            layout {
                "gradlew".file()
                ".gitignore".file()
                "sample" { "jvm".ignore() }
            }
        }
    }

    "ignore() したディレクトリの変更は no role と数えず、警告なしの ignored に分けて出す" {
        withRepository { repo ->
            repo.write("domain/GetUserUseCase.kt", "class GetUserUseCase\n")
            repo.commit("initial")
            repo.write("domain/GetUserUseCase.kt", "class GetUserUseCase {\n}\n")
            repo.write("sample/jvm/src/Foo.kt", "class Foo\n")
            repo.write("notes.txt", "no role\n")
            repo.commit("change")

            val out = repo.dir.resolve("out")
            ignoringArch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val markdown = allMarkdown(out)
            markdown shouldContain "3 files changed, +4 -1. 1 of 2 roles touched, 1 file in no role, 1 file ignored."
            // Only the file the architecture test fails on is warned about.
            markdown shouldContain "> 1 file is in no role: no layout { } allows it, so the architecture test will fail on it."
            markdown shouldContain "| **(no role)** | | +1&nbsp;-0 | 1 |\n| &nbsp;&nbsp;└ `notes.txt` _(added)_ |"
            markdown shouldContain "| **(ignored)** | | +1&nbsp;-0 | 1 |\n| &nbsp;&nbsp;└ `sample/jvm/src/Foo.kt` _(added)_ |"
            markdown shouldContain "_(ignored): Files under a directory `ignore()` leaves out of the layout. " +
                "The architecture test does not look at them._"
            out.resolve("diff-report.files-in-no-role.md").readText() shouldNotContain "sample/jvm"
            // The ignored files are listed in the summary's table; there is no listing of them apart.
            out.resolve("diff-report.files-by-role.md").exists() shouldBe false

            val html = out.resolve("diff-report.html").readText()
            html shouldContain "1 file no layout { } allows. The architecture test will fail on it."
            html shouldContain "1 file under ignore(). The architecture test does not look at it."
            html shouldContain "data-key=\"ignored\""
            html shouldContain "class=\"file ignored-file\""
            // The header's warning counts the no-role file alone.
            html shouldContain "data-stat=\"no-role\">1</span>"
            html shouldContain "<div class=\"ignored-stat\"><span class=\"num\" data-stat=\"ignored\">1</span>"
        }
    }

    "変更が ignore() したディレクトリだけなら警告を出さない" {
        withRepository { repo ->
            repo.commit("initial")
            repo.write("sample/jvm/src/Foo.kt", "class Foo\n")
            repo.commit("change")

            val out = repo.dir.resolve("out")
            ignoringArch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val markdown = allMarkdown(out)
            markdown shouldContain "0 of 2 roles touched, 1 file ignored."
            markdown shouldNotContain "[!WARNING]"
            markdown shouldNotContain "no role"
            out.resolve("diff-report.files-in-no-role.md").exists() shouldBe false
            val html = out.resolve("diff-report.html").readText()
            html shouldContain "<div class=\"warn-stat\" hidden>"
            html shouldContain "<div class=\"ignored-stat\"><span class=\"num\" data-stat=\"ignored\">1</span>"
            html shouldNotContain "data-key=\"no-role\""
            html shouldContain "data-collapsed-default=\"true\" data-files=\"1\" data-key=\"ignored\""
        }
    }
})

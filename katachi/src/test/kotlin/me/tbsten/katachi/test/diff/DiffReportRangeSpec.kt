package me.tbsten.katachi.test.diff

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.processor.internal.process

/** Which two trees katachiDiff compares, and the SHAs its copyable git diff commands are pinned to. */
@OptIn(ExperimentalKatachiApi::class)
class DiffReportRangeSpec : FreeSpec({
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

    "コピーできる git diff のコマンドは ref ではなく SHA で固定される" {
        withRepository { repo ->
            repo.write("domain/GetUserUseCase.kt", "class GetUserUseCase\n")
            repo.commit("initial")
            repo.write("domain/GetUserUseCase.kt", "class GetUserUseCase {\n}\n")
            repo.commit("change")
            val before = repo.git("rev-parse", "HEAD~1").trim()
            val after = repo.git("rev-parse", "HEAD").trim()

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val markdown = allMarkdown(out)
            // The Markdown lists no role's files, so the commands for them are in the HTML.
            markdown shouldNotContain "git diff"
            markdown shouldNotContain "[!WARNING]"
            out.resolve("diff-report.html").readText() shouldNotContain "data-key=\"no-role\""
            markdown shouldNotContain "git diff HEAD"
            out.resolve("diff-report.html").readText() shouldContain "git diff $before..$after -- domain/GetUserUseCase.kt"
        }
    }

    "作業ツリーと比べるときも before 側は SHA で固定される" {
        withRepository { repo ->
            repo.write("domain/GetUserUseCase.kt", "class GetUserUseCase\n")
            repo.commit("initial")
            repo.write("domain/GetUserUseCase.kt", "class GetUserUseCase {\n}\n")
            val before = repo.git("rev-parse", "HEAD").trim()

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            out.resolve("diff-report.html").readText() shouldContain "git diff $before -- domain/GetUserUseCase.kt"
        }
    }

    "after を空にすると作業ツリーと比べ、未追跡のファイルも数える" {
        withRepository { repo ->
            repo.write("domain/GetUserUseCase.kt", "class GetUserUseCase\n")
            repo.commit("initial")
            repo.write("domain/SaveUserUseCase.kt", "class SaveUserUseCase\nfun x() {}\n")

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            allMarkdown(out) shouldContain "`…/SaveUserUseCase.kt` _(untracked)_ | ${squares("🟨", 1)} | +2&nbsp;-0"
            // git diff never shows an untracked file, so the command compares it with an empty file.
            out.resolve("diff-report.html").readText() shouldContain
                "git diff --no-index -- /dev/null domain/SaveUserUseCase.kt"
        }
    }
})

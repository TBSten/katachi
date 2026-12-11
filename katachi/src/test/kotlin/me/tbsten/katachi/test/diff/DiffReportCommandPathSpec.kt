package me.tbsten.katachi.test.diff

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.processor.internal.process

/** The paths in the copyable git diff commands: from the repository root, quoted, and with the old path of a rename. */
@OptIn(ExperimentalKatachiApi::class)
class DiffReportCommandPathSpec : FreeSpec({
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

    "プロジェクトがリポジトリの一部なら、コマンドのパスはリポジトリの root から書く" {
        withRepository { repo ->
            repo.write("proj/gradlew", "")
            repo.write("proj/domain/GetUserUseCase.kt", "class GetUserUseCase\n")
            repo.commit("initial")
            repo.write("proj/domain/GetUserUseCase.kt", "class GetUserUseCase {\n}\n")
            repo.commit("change")
            val before = repo.git("rev-parse", "HEAD~1").trim()
            val after = repo.git("rev-parse", "HEAD").trim()

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir.resolve("proj")),
            ).getOrThrow()

            val markdown = allMarkdown(out)
            out.resolve("diff-report.html").readText() shouldContain "git diff $before..$after -- proj/domain/GetUserUseCase.kt"
            markdown shouldContain "# Architecture diff report: HEAD~1 (${before.take(7)})..HEAD (${after.take(7)})"
        }
    }

    "コマンドのパスはシェルが読み替えないよう引用し、貼り付けてもそのファイルの差分を出すだけ" {
        withRepository { repo ->
            repo.commit("initial")
            // The author of the change picks the names, and the reader pastes the command into a shell.
            repo.write("notes/x;touch PWNED;#it's here.txt", "hello\n")
            repo.commit("change")
            val before = repo.git("rev-parse", "HEAD~1").trim()
            val after = repo.git("rev-parse", "HEAD").trim()

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val command = "git diff $before..$after -- 'notes/x;touch PWNED;#it'\\''s here.txt'"
            out.resolve("diff-report.files-in-no-role.md").readText() shouldContain "`$command`"
            out.resolve("diff-report.html").readText() shouldContain "data-command=\"$command\""
            sh(repo.dir, command) shouldContain "+hello"
            repo.dir.resolve("PWNED").exists() shouldBe false
        }
    }

    "名前を変えたファイルのコマンドは古いパスも渡し、名前の変更として見せる" {
        withRepository { repo ->
            repo.write("domain/GetUserUseCase.kt", "class GetUserUseCase {\n    fun a() = 1\n    fun b() = 2\n}\n")
            repo.commit("initial")
            repo.git("mv", "domain/GetUserUseCase.kt", "domain/FetchUserUseCase.kt")
            repo.commit("rename")
            val before = repo.git("rev-parse", "HEAD~1").trim()
            val after = repo.git("rev-parse", "HEAD").trim()

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val command = "git diff -M $before..$after -- domain/GetUserUseCase.kt domain/FetchUserUseCase.kt"
            out.resolve("diff-report.html").readText() shouldContain "data-command=\"$command\""
            // Given the new path alone, git shows the whole file as added rather than as this rename.
            sh(repo.dir, command) shouldContain "rename from domain/GetUserUseCase.kt"
        }
    }
})

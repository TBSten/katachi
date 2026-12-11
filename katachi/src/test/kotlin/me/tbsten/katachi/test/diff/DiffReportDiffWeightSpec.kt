package me.tbsten.katachi.test.diff

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.diff.KatachiInvalidDefinitionDiffWeightException
import me.tbsten.katachi.diff.KatachiInvalidDiffWeightException
import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.processor.internal.process

/** The diffWeight a definition and the caller give, and the names and values they are refused for. */
@OptIn(ExperimentalKatachiApi::class)
class DiffReportDiffWeightSpec : FreeSpec({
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

    "定義の diffWeight が効き、group の値は role が自分で書かない限り引き継がれる" {
        val weighted = architecture {
            files = wholeTree()
            "Presentation".group {
                diffWeight = 3.0
                "ViewModel".role { layout { "app" / "**" / "*ViewModel.kt".file() } }
                "Screen".role {
                    diffWeight = 10.0
                    layout { "app" / "**" / "*Screen.kt".file() }
                }
            }
            "Domain".group {
                "UseCase".role { layout { "domain" / "*UseCase.kt".file() } }
            }
            "Root".role { layout { "gradlew".file(); ".gitignore".file() } }
        }
        withRepository { repo ->
            repo.commit("initial")
            repo.write("app/home/HomeViewModel.kt", "a\n")
            repo.write("app/home/HomeScreen.kt", "a\n")
            repo.write("domain/GetUserUseCase.kt", "a\n")
            repo.commit("change")

            val out = repo.dir.resolve("out")
            weighted.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            val html = out.resolve("diff-report.html").readText()
            html shouldContain "ViewModel <span class=\"weight\">×3</span>"
            html shouldContain "Screen <span class=\"weight\">×10</span>"
            html shouldContain "data-weighted=\"10.0\""
            html shouldNotContain "UseCase <span class=\"weight\">"

            // An entry passed to the report wins over the definition, even on a less specific name.
            weighted.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path, weights = listOf("Presentation=0.5")),
                RealFileSystem(repo.dir),
            ).getOrThrow()
            val overridden = out.resolve("diff-report.html").readText()
            overridden shouldContain "ViewModel <span class=\"weight\">×0.5</span>"
            overridden shouldContain "Screen <span class=\"weight\">×0.5</span>"
        }
    }

    "定義の diffWeight が負なら、書いた場所を挙げて失敗する" {
        val negative = architecture {
            files = wholeTree()
            "Domain".group {
                "UseCase".role {
                    diffWeight = -1.0
                    layout { "domain" / "*UseCase.kt".file() }
                }
            }
        }
        withRepository { repo ->
            repo.commit("initial")
            val failure = negative.process(
                DiffReport,
                DiffReport.Args(markdownOutputFile = repo.dir.resolve("out/diff-report.md").path),
                RealFileSystem(repo.dir),
            ).exceptionOrNull()
            (failure as? KatachiInvalidDefinitionDiffWeightException)?.qualifiedName shouldBe "Domain.UseCase"
        }
    }

    "存在しない名前の重みは定義の名前を挙げて失敗する" {
        withRepository { repo ->
            repo.commit("initial")
            val failure = arch.process(
                DiffReport,
                DiffReport.Args(weights = listOf("Nowhere=2"), markdownOutputFile = repo.dir.resolve("out/diff-report.md").path),
                RealFileSystem(repo.dir),
            ).exceptionOrNull()
            (failure is KatachiInvalidDiffWeightException) shouldBe true
        }
    }
})

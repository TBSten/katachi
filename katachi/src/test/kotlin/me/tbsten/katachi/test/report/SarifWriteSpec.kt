package me.tbsten.katachi.test.report

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import me.tbsten.katachi.check.KatachiArchitectureAssertionError
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.internal.BaselineEnvironment
import me.tbsten.katachi.check.internal.assertWith
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.report.internal.SarifEnvironment
import me.tbsten.katachi.report.internal.numberedSarifPath
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.repositoryOf
import me.tbsten.katachi.test.dsl.files.FakeFileSystem

/** A definition that allows `README.md` and nothing else. */
private fun definition(): Architecture = architectureOf {
    "Readme".role { layout { "README.md".file() } }
}

/** The fake repository `assertWith` walks, at `/repo`, with [extra] files nothing allows. */
private fun repository(vararg extra: String): FakeFileSystem = repositoryOf {
    "README.md"()
    for (path in extra) path()
}

private fun Architecture.run(tree: FakeFileSystem, sarif: SarifEnvironment): List<Violation> =
    assertWith(tree, emptyList(), 10, BaselineEnvironment(standardError = { }), sarif)

/**
 * The write half: numbering, within one JVM and across the test JVMs of one Test task, the real
 * disk, and the way `assertWith` writes -- only when asked, before it throws, and never failing
 * the check over it.
 */
class SarifWriteSpec : FreeSpec({
    "連番" - {
        "1 回目はそのまま、2 回目から -2, -3 を拡張子の前に付ける" {
            val file = FsPath.of("/repo/build/reports/katachi/katachi.sarif")
            numberedSarifPath(file, 1) shouldBe file
            numberedSarifPath(file, 2).value shouldBe "/repo/build/reports/katachi/katachi-2.sarif"
            numberedSarifPath(file, 3).value shouldBe "/repo/build/reports/katachi/katachi-3.sarif"
            numberedSarifPath(FsPath.of("/repo/report"), 2).value shouldBe "/repo/report-2"
            numberedSarifPath(FsPath.of("katachi.sarif"), 2).value shouldBe "katachi-2.sarif"
        }

        "同じパスに 2 回書くと 2 回目は連番で、標準エラーに注意が出る" {
            val tree = FakeSarifTree()
            val err = mutableListOf<String>()
            val sarif = "/repo/build/reports/katachi/katachi.sarif"

            repeat(2) {
                shouldThrow<KatachiArchitectureAssertionError> {
                    definition().run(repository("notes.md"), tree.environment(sarif = sarif, standardError = err, prefix = null))
                }
            }

            tree.writes.map { it.first.value } shouldContainExactly listOf(
                "/repo/build/reports/katachi/katachi.sarif",
                "/repo/build/reports/katachi/katachi-2.sarif",
            )
            err.single() shouldBe
                "Warning: file:///repo/build/reports/katachi/katachi.sarif already exists, so this run was written to " +
                "file:///repo/build/reports/katachi/katachi-2.sarif instead. Either another assert() of this run wrote " +
                "it, in this JVM or in another test JVM, or an earlier run left it and nothing deleted it before this " +
                "one. Upload every numbered file next to it too, or give each architecture test its own " +
                "-Dkatachi.report.sarif path."
        }

        "ほかの JVM が先に取った番号は上書きせず、空いている最初の番号に書く" {
            val tree = FakeSarifTree(
                "/repo/build/reports/katachi/katachi.sarif" to "another JVM",
                "/repo/build/reports/katachi/katachi-2.sarif" to "yet another JVM",
            )

            shouldThrow<KatachiArchitectureAssertionError> {
                definition().run(
                    repository("notes.md"),
                    tree.environment(sarif = "/repo/build/reports/katachi/katachi.sarif", prefix = null),
                )
            }

            tree.writes.single().first.value shouldBe "/repo/build/reports/katachi/katachi-3.sarif"
            tree.readText(FsPath.of("/repo/build/reports/katachi/katachi.sarif")) shouldBe "another JVM"
        }
    }

    "別々の test JVM" - {
        // What `forkEvery = 1` and `maxParallelForks = 2` make of one Test task: JVMs of their own, every one handed
        // the same -Dkatachi.report.sarif, and none of them knowing what the others wrote.
        "forkEvery = 1 のように順に走った 2 つの JVM の結果が、katachi.sarif と katachi-2.sarif に両方残る" {
            withTempSarifDirectory { directory ->
                val target = File(directory, "katachi.sarif")

                testJvm(extraFile = "first.md", target).finish()
                val second = testJvm(extraFile = "second.md", target).finish()

                directory.list().orEmpty().sorted() shouldContainExactly listOf("katachi-2.sarif", "katachi.sarif")
                File(directory, "katachi.sarif").readText() shouldContain "first.md"
                File(directory, "katachi-2.sarif").readText() shouldContain "second.md"
                second shouldContain "katachi.sarif already exists, so this run was written to"
            }
        }

        "maxParallelForks = 2 のように同時に走っても、どちらの結果も上書きされない" {
            withTempSarifDirectory { directory ->
                val target = File(directory, "katachi.sarif")

                listOf(testJvm(extraFile = "first.md", target), testJvm(extraFile = "second.md", target))
                    .forEach { it.finish() }

                directory.list().orEmpty().sorted() shouldContainExactly listOf("katachi-2.sarif", "katachi.sarif")
                val reports = directory.listFiles().orEmpty().map { it.readText() }
                reports.count { "first.md" in it && "second.md" !in it } shouldBe 1
                reports.count { "second.md" in it && "first.md" !in it } shouldBe 1
            }
        }
    }
})

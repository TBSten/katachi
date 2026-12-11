package me.tbsten.katachi.test.check

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.IOException
import me.tbsten.katachi.check.KatachiArchitectureAssertionError
import me.tbsten.katachi.check.UncheckedFile
import me.tbsten.katachi.check.internal.assert
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.test.dsl.files.ThrowingFileSystem
import me.tbsten.katachi.test.dsl.files.failingAt
import me.tbsten.katachi.test.dsl.files.failingToListAt

/** How scan failures are reported, and what assert does with them. */
class ScanFailureReportSpec : FreeSpec({
    "報告" - {
        val openDefinition = layoutArchitecture { "src" { anyFile() } }
        val openTree = repositoryOf { "src" { "App.kt"(); "Broken.kt"() } }
        val openBroken = openTree.failingAt(brokenFile) { IOException("cannot read Broken.kt") }

        "UncheckedFile のブロックに cause の型名とメッセージが出る" {
            openDefinition.validate(openBroken).report() shouldBe
                """
                Katachi check failed: 1 violation (Failed: 1)

                [UncheckedFile] src/Broken.kt
                  Katachi failed while checking this file, so nothing is known about it.
                  Cause: java.io.IOException: cannot read Broken.kt

                  How to fix:
                    - Check that the file is readable, then run the check again
                    - If it is, report this at https://github.com/TBSten/katachi/issues with the cause above

                1 file could not be checked.
                """.trimIndent()
        }

        "UncheckedDirectory のブロックは配下を見ていないことを言う" {
            val directoryDefinition = layoutArchitecture { "src" { "broken" { anyFile() } } }
            val directoryTree = repositoryOf { "src" { "broken" { "a.kt"() } } }

            directoryDefinition
                .validate(directoryTree.failingToListAt("/repo/src/broken") { IOException("cannot list broken") })
                .report() shouldBe
                """
                Katachi check failed: 1 violation (Failed: 1)

                [UncheckedDirectory] src/broken
                  Katachi failed while checking this directory. Nothing below it was checked.
                  Cause: java.io.IOException: cannot list broken

                  How to fix:
                    - Check that the directory is readable, then run the check again
                    - If it is, report this at https://github.com/TBSten/katachi/issues with the cause above

                1 directory could not be checked.
                """.trimIndent()
        }

        "末尾に検査できなかった件数の行が出る" {
            scanFailureDefinition
                .validate(scanFailureTree.failingAt(brokenFile) { IOException("cannot read it") })
                .report()
                .lines()
                .last() shouldBe "1 file could not be checked."
        }

        "打ち切られてもその行は消えない" {
            scanFailureDefinition
                .validate(scanFailureTree.failingAt(brokenFile) { IOException("cannot read it") })
                .report(maxViolations = 1)
                .lines()
                .last() shouldBe "1 file could not be checked."
        }

        "ファイルとディレクトリが混ざると paths と書く" {
            val mixedDefinition = layoutArchitecture {
                "src" {
                    "App".ktFile()
                    "broken" { anyFile() }
                }
            }
            val mixedTree = repositoryOf {
                "src" {
                    "App.kt"()
                    "Broken.kt"()
                    "broken" { "a.kt"() }
                }
            }
            val mixed = ThrowingFileSystem(
                delegate = mixedTree,
                onIsDirectory = mapOf(brokenFile to { IOException("cannot read it") }),
                onList = mapOf("/repo/src/broken" to { IOException("cannot list it") }),
            )

            mixedDefinition.validate(mixed).report().lines().last() shouldBe "2 paths could not be checked."
        }

        "例外が出なければ報告はその行を持たない" {
            scanFailureDefinition.validate(scanFailureTree).report() shouldNotContain "could not be checked."
        }
    }

    "assert" - {
        "検査できなかったファイルだけでも検査は失敗する" {
            val openDefinition = layoutArchitecture { "src" { anyFile() } }
            val openTree = repositoryOf { "src" { "App.kt"(); "Broken.kt"() } }

            val failure = shouldThrow<KatachiArchitectureAssertionError> {
                openDefinition.assert(openTree.failingAt(brokenFile) { IOException("cannot read it") })
            }

            failure.message!! shouldContain "[UncheckedFile] file:///repo/src/Broken.kt"
            failure.message!!.lines().last() shouldBe "1 file could not be checked."
        }
    }
})

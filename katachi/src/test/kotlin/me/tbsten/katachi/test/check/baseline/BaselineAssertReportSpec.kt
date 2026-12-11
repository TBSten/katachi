package me.tbsten.katachi.test.check.baseline

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.check.KatachiArchitectureAssertionError
import me.tbsten.katachi.check.StaleBaselineEntry
import me.tbsten.katachi.check.internal.BaselineEnvironment
import me.tbsten.katachi.check.internal.assertWith
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.KatachiInvalidBaselinePathException
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.repositoryOf
import me.tbsten.katachi.test.dsl.files.FakeFileSystem

/** A definition that allows `README.md` and nothing else, with or without a baseline. */
private fun definition(withBaseline: Boolean = true): Architecture = architectureOf {
    if (withBaseline) baseline()
    "Readme".role { layout { "README.md".file() } }
}

/** The role function the baseline guide has users write, named like the old `baselineFile()`. */
private fun DeclarationContainerScope.baselineFile() = "BaselineFile".role {
    layout { "katachi-baseline.json".file() }
}

/** A tree holding the allowed file plus [extra] files nothing allows. */
private fun treeWith(vararg extra: String): FakeFileSystem = repositoryOf {
    "README.md"()
    for (path in extra) path()
}

private fun Architecture.run(
    tree: FakeFileSystem,
    environment: BaselineEnvironment,
    vararg checks: ArchitectureProcessor<Unit, List<Violation>>,
    maxViolations: Int = 10,
): List<Violation> = assertWith(tree, checks.toList(), maxViolations, environment)

private fun Architecture.failure(
    tree: FakeFileSystem,
    environment: BaselineEnvironment,
    vararg checks: ArchitectureProcessor<Unit, List<Violation>>,
    maxViolations: Int = 10,
): KatachiArchitectureAssertionError =
    shouldThrow<KatachiArchitectureAssertionError> { run(tree, environment, *checks, maxViolations = maxViolations) }

/** Validating the baseline's path, declaring the ledger file, and how the report looks. */
class BaselineAssertReportSpec : FreeSpec({
    "パスの検証" - {
        for (path in listOf("", "/abs/katachi-baseline.json", "C:/katachi-baseline.json", "../katachi-baseline.json", "a/../b.json", "config\\baseline.json", "./katachi-baseline.json", "config//baseline.json", "config/", ".", "config/./baseline.json")) {
            "\"$path\" は定義を評価した時点で KatachiInvalidBaselinePathException になる" {
                val failure = shouldThrow<KatachiInvalidBaselinePathException> {
                    architectureOf { baseline(path) }
                }
                failure.path shouldBe path
                failure.message shouldContain "BaselineAssertReportSpec.kt"
            }
        }

        "既定のパスは katachi-baseline.json で、相対パスはそのまま持つ" {
            architectureOf { baseline() }.baseline!!.path shouldBe "katachi-baseline.json"
            architectureOf { baseline("config/katachi/baseline.json") }.baseline!!.path shouldBe
                "config/katachi/baseline.json"
            architectureOf { }.baseline.shouldBeNull()
        }

        "2回呼ぶと後から渡したパスが使われる" {
            architectureOf {
                baseline()
                baseline("config/katachi-baseline.json")
            }.baseline!!.path shouldBe "config/katachi-baseline.json"
        }

        "利用者が baselineFile() という Role の関数を定義しても baseline() と衝突しない" {
            val arch = architectureOf {
                baseline()
                baselineFile()
            }
            arch.baseline!!.path shouldBe "katachi-baseline.json"
            arch.roles.map { it.name } shouldBe listOf("BaselineFile")
        }
    }

    "台帳ファイルの宣言" - {
        "update のとき、台帳ファイルがどの layout にも無ければ警告する" {
            val err = mutableListOf<String>()
            definition().run(treeWith("notes.md"), environmentOf(MemoryBaselineStore(), update = true, standardError = err))

            err.joinToString("\n") shouldContain "UnexpectedFile"
        }

        "宣言してあれば警告しない" {
            val err = mutableListOf<String>()
            val declared = architectureOf {
                baseline()
                "Readme".role { layout { "README.md".file() } }
                "BaselineFile".role { layout { "katachi-baseline.json".file() } }
            }
            declared.run(treeWith("notes.md"), environmentOf(MemoryBaselineStore(), update = true, standardError = err))

            err.joinToString("\n") shouldNotContain "UnexpectedFile"
        }
    }

    "報告の見た目" - {
        "棚上げの件数・超過・stale のブロックが決まった形で、打ち切りの行より後ろに出る" {
            val store = MemoryBaselineStore(
                BASELINE_FILE to """
                    {
                      "version": 1,
                      "checks": {
                        "me.tbsten.katachi.check.LayoutCheck": [
                          {"rule": "UnexpectedFile", "path": "gone.md", "count": 2},
                          {"rule": "UnexpectedFile", "path": "held.md"}
                        ],
                        "$SCRIPTED": [
                          {"rule": "TodoRule", "path": "x.kt"}
                        ]
                      }
                    }
                """.trimIndent() + "\n",
            )
            val check = ScriptedCheck(List(2) { ForeignViolation("x.kt") })

            val message = definition()
                .failure(treeWith("held.md", "n1.md", "n2.md"), environmentOf(store), check, maxViolations = 3)
                .message!!

            message.lines().first() shouldBe
                "Katachi check failed: 5 violations (Unexpected: 2, FileConstraint: 2, Stale: 1)"
            message shouldContain """
                [StaleBaselineEntry] file:///repo/gone.md
                  Baseline: file:///repo/katachi-baseline.json (me.tbsten.katachi.check.LayoutCheck)
                  Rule: UnexpectedFile, allowed 2, found 0

                  How to fix:
                    - Every violation this entry held back is gone. Remove the entry by re-running the architecture test with
                        -Dkatachi.baseline.prune=true
            """.trimIndent()
            message shouldNotContain "held.md"
            message.endsWith(
                """
                Showing first 3 (2 more: Unexpected 1, FileConstraint 1)
                  To show every block, run with -Dkatachi.maxViolations=all, or set maxViolations in assert().

                Baseline file:///repo/katachi-baseline.json held back 1 violation.
                2 violations reported in full because their baseline entries allow fewer.
                """.trimIndent(),
            ) shouldBe true
        }

        "件数が減った stale のブロックは減った件数と prune を示す" {
            val store = MemoryBaselineStore(
                BASELINE_FILE to """
                    {"version": 1, "checks": {"me.tbsten.katachi.check.LayoutCheck": [{"rule": "UnexpectedFile", "path": "n1.md", "count": 3}]}}
                """.trimIndent(),
            )

            val message = definition().failure(treeWith("n1.md"), environmentOf(store)).message!!

            message shouldContain listOf(
                "  Rule: UnexpectedFile, allowed 3, found 1",
                "",
                "  How to fix:",
                "    - 2 violations this entry held back are gone. Shrink the entry by re-running the architecture test with",
                "        -Dkatachi.baseline.prune=true",
            ).joinToString("\n")
        }
    }
})

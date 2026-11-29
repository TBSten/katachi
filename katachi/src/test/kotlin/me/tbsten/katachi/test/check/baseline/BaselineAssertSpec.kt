package me.tbsten.katachi.test.check.baseline

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.check.KatachiArchitectureAssertionError
import me.tbsten.katachi.check.KatachiBaselineNotFoundException
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.StaleBaselineEntry
import me.tbsten.katachi.check.internal.BaselineEnvironment
import me.tbsten.katachi.check.internal.assertWith
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.Architecture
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

class BaselineAssertSpec : FreeSpec({
    "baseline を指定しないとき" - {
        "validate と assert の結果が今までと同じで、update を指定しても何も書かない" {
            val tree = treeWith("notes.md", "legacy/Old.kt")
            val store = MemoryBaselineStore()
            val plain = definition(withBaseline = false)

            val before = plain.validate(tree).map { "[${it.label}] ${it.path}" }
            val normal = plain.failure(tree, environmentOf(store))
            val updating = plain.failure(tree, environmentOf(store, update = true))

            before shouldContainExactly listOf("[UnexpectedDirectory] legacy", "[UnexpectedFile] notes.md")
            normal.message shouldBe updating.message
            normal.message shouldNotContain "Baseline"
            store.writes shouldBe 0
        }
    }

    "ファイルが無いとき" - {
        "普段の実行では KatachiBaselineNotFoundException になり、場所と作るコマンドを示す" {
            val failure = shouldThrow<KatachiBaselineNotFoundException> {
                definition().run(treeWith("notes.md"), environmentOf(MemoryBaselineStore()))
            }
            failure.message shouldContain BASELINE_URI
            failure.message shouldContain "-Dkatachi.baseline.update=true"
        }

        "update では新しく作られ、テストは緑で、中身は決まった形になる" {
            val store = MemoryBaselineStore()
            val err = mutableListOf<String>()

            definition().run(treeWith("notes.md", "legacy/Old.kt"), environmentOf(store, update = true, standardError = err))

            store.files[BASELINE_FILE] shouldBe """
                {
                  "version": 1,
                  "checks": {
                    "me.tbsten.katachi.check.LayoutCheck": [
                      {"rule": "UnexpectedDirectory", "path": "legacy"},
                      {"rule": "UnexpectedFile", "path": "notes.md"}
                    ]
                  }
                }
            """.trimIndent() + "\n"
            err.joinToString("\n") shouldContain "Katachi baseline $BASELINE_URI: 2 violations recorded in 2 entries (+2, -0)."
        }
    }

    "突き合わせ" - {
        "既存の違反だけなら通り、棚上げした件数を stderr に出す" {
            val store = MemoryBaselineStore()
            val tree = treeWith("notes.md", "legacy/Old.kt")
            definition().run(tree, environmentOf(store, update = true))
            val err = mutableListOf<String>()

            val result = definition().run(tree, environmentOf(store, standardError = err))

            result.shouldBeEmpty()
            err shouldContainExactly listOf("Baseline $BASELINE_URI held back 2 violations.")
        }

        "新しい違反が1件あると、その1件だけが報告されて落ち、棚上げの件数の行も出る" {
            val store = MemoryBaselineStore()
            definition().run(treeWith("notes.md"), environmentOf(store, update = true))

            val failure = definition().failure(treeWith("notes.md", "new.md"), environmentOf(store))

            failure.violations.map { "[${it.label}] ${it.path}" } shouldContainExactly listOf("[UnexpectedFile] new.md")
            failure.message!!.lines().first() shouldBe "Katachi check failed: 1 violation (Unexpected: 1)"
            failure.message shouldNotContain "notes.md"
            failure.message!!.lines().last() shouldBe "Baseline $BASELINE_URI held back 1 violation."
        }

        "改名・移動するとパスが変わり、新しい違反と stale が1件ずつ出る" {
            val store = MemoryBaselineStore()
            definition().run(treeWith("notes.md"), environmentOf(store, update = true))

            val failure = definition().failure(treeWith("docs.md"), environmentOf(store))

            failure.violations.map { "[${it.label}] ${it.path}" } shouldContainExactly listOf(
                "[UnexpectedFile] docs.md",
                "[StaleBaselineEntry] notes.md",
            )
        }

        "台帳にある UnexpectedDirectory の下にファイルを足しても通る（既知の穴）" {
            // TODO: v0.3 may hold the number of files below such a directory in the entry. This
            //  spec pins today's behaviour so that change shows up here.
            val store = MemoryBaselineStore()
            definition().run(treeWith("legacy/Old.kt"), environmentOf(store, update = true))

            definition().run(treeWith("legacy/Old.kt", "legacy/New.kt", "legacy/deep/Newer.kt"), environmentOf(store))
                .shouldBeEmpty()
        }

        "assertNoErrors が返すのは突き合わせたあとの Warning だけ" {
            val store = MemoryBaselineStore()
            val check = ScriptedCheck(listOf(ForeignViolation("a.kt"), ForeignViolation("w.kt", severity = Severity.Warning)))
            definition().run(treeWith(), environmentOf(store, update = true), check)

            val result = definition().run(treeWith(), environmentOf(store), check)

            result.map { "[${it.label}] ${it.path}" } shouldContainExactly listOf("[TodoRule] w.kt")
        }
    }
})

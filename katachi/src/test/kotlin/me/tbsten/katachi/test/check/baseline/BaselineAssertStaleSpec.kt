package me.tbsten.katachi.test.check.baseline

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.check.KatachiArchitectureAssertionError
import me.tbsten.katachi.check.KatachiBaselineUpdateInCiException
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.StaleBaselineEntry
import me.tbsten.katachi.check.ViolationKind
import me.tbsten.katachi.check.internal.BaselineEnvironment
import me.tbsten.katachi.check.internal.assertWith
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

/** Stale entries and prune, partial results, what a check carries, and CI. */
class BaselineAssertStaleSpec : FreeSpec({
    "stale と prune" - {
        "解消済みの項目は StaleBaselineEntry の Error で落ちる" {
            val store = MemoryBaselineStore()
            definition().run(treeWith("notes.md", "todo.md"), environmentOf(store, update = true))

            val failure = definition().failure(treeWith("notes.md"), environmentOf(store))

            val stale = failure.violations.filterIsInstance<StaleBaselineEntry>().single()
            stale.kind shouldBe ViolationKind.Stale
            stale.severity shouldBe Severity.Error
            stale.label shouldBe "StaleBaselineEntry"
            stale.path shouldBe "todo.md"
            stale.allowed shouldBe 1
            stale.found shouldBe 0
            failure.message shouldContain "-Dkatachi.baseline.prune=true"
        }

        "prune で解消済みが消え、新しい違反は足されない" {
            val store = MemoryBaselineStore()
            definition().run(treeWith("notes.md", "todo.md"), environmentOf(store, update = true))

            // Fixed todo.md, and added new.md in the same change.
            val failure = definition().failure(treeWith("notes.md", "new.md"), environmentOf(store, prune = true))

            failure.violations.map { "[${it.label}] ${it.path}" } shouldContainExactly listOf("[UnexpectedFile] new.md")
            store.files[BASELINE_FILE]!! shouldNotContain "todo.md"
            store.files[BASELINE_FILE]!! shouldNotContain "new.md"
            store.files[BASELINE_FILE]!! shouldContain "notes.md"
        }

        "prune のあとは緑になる" {
            val store = MemoryBaselineStore()
            definition().run(treeWith("notes.md", "todo.md"), environmentOf(store, update = true))
            definition().run(treeWith("notes.md"), environmentOf(store, prune = true))

            definition().run(treeWith("notes.md"), environmentOf(store)).shouldBeEmpty()
        }

        "全部消えても空の checks としてファイルは残り、定義から外せると知らせる" {
            val store = MemoryBaselineStore()
            definition().run(treeWith("notes.md"), environmentOf(store, update = true))
            val err = mutableListOf<String>()

            definition().run(treeWith(), environmentOf(store, prune = true, standardError = err))

            store.files[BASELINE_FILE]!! shouldContain "\"checks\": {}"
            err.joinToString("\n") shouldContain "baseline(...)"
        }

        "中身が変わらなければファイルに書かない" {
            val store = MemoryBaselineStore()
            definition().run(treeWith("notes.md"), environmentOf(store, update = true))
            val writes = store.writes

            definition().run(treeWith("notes.md"), environmentOf(store, update = true))
            definition().run(treeWith("notes.md"), environmentOf(store, prune = true))

            store.writes shouldBe writes
        }
    }

    "部分的な結果" - {
        "update の実行に Failed があると、ファイルに書かずに失敗する" {
            val store = MemoryBaselineStore()

            val failure = definition().failure(treeWith("notes.md"), environmentOf(store, update = true), ThrowingScriptedCheck())

            failure.violations.map { it.label } shouldContainExactly listOf("UnexpectedFile", "UncheckedCheck")
            store.writes shouldBe 0
            store.files[BASELINE_FILE].shouldBeNull()
        }
    }

    "check の持ち物" - {
        "別々の check の組で update しても互いの項目を消さない" {
            val store = MemoryBaselineStore()
            val scripted = ScriptedCheck(listOf(ForeignViolation("a.kt")))
            definition().run(treeWith("notes.md"), environmentOf(store, update = true), scripted)
            val err = mutableListOf<String>()

            // Only the layout check runs this time, and the project changed in the meantime.
            definition().run(treeWith("todo.md"), environmentOf(store, update = true, standardError = err))

            val text = store.files[BASELINE_FILE]!!
            text shouldContain "\"path\": \"a.kt\""
            text shouldContain "\"path\": \"todo.md\""
            text shouldNotContain "notes.md"
            err.joinToString("\n") shouldContain "Kept 1 entry of checks that did not run: $SCRIPTED"
        }

        "stale の判定は走った check の分だけ" {
            val store = MemoryBaselineStore()
            definition().run(treeWith("notes.md"), environmentOf(store, update = true), ScriptedCheck(listOf(ForeignViolation("a.kt"))))

            // ScriptedCheck does not run, so its entry is neither matched nor stale.
            definition().run(treeWith("notes.md"), environmentOf(store)).shouldBeEmpty()
            // It runs and finds nothing: now its entry is stale.
            definition().failure(treeWith("notes.md"), environmentOf(store), ScriptedCheck())
                .violations.map { "[${it.label}] ${it.path}" } shouldContainExactly listOf("[StaleBaselineEntry] a.kt")
        }
    }

    "CI" - {
        "CI=true で update を指定すると KatachiBaselineUpdateInCiException" {
            shouldThrow<KatachiBaselineUpdateInCiException> {
                definition().run(treeWith("notes.md"), environmentOf(MemoryBaselineStore(), update = true, ci = true))
            }.message shouldContain "katachi.baseline.update"
        }

        "CI=true で prune を指定すると KatachiBaselineUpdateInCiException" {
            shouldThrow<KatachiBaselineUpdateInCiException> {
                definition().run(treeWith("notes.md"), environmentOf(MemoryBaselineStore(), prune = true, ci = true))
            }.message shouldContain "katachi.baseline.prune"
        }

        "CI=true でも普段の実行はそのまま突き合わせる" {
            val store = MemoryBaselineStore()
            definition().run(treeWith("notes.md"), environmentOf(store, update = true))

            definition().run(treeWith("notes.md"), environmentOf(store, ci = true)).shouldBeEmpty()
        }
    }
})

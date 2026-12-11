package me.tbsten.katachi.test.check

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.check.DEFAULT_MAX_VIOLATIONS
import me.tbsten.katachi.check.KatachiArchitectureAssertionError
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.internal.assertNoErrors
import me.tbsten.katachi.check.internal.assertWith
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.processor.ArchitectureProcessorNoArg
import me.tbsten.katachi.test.dsl.files.FakeFileSystem

private const val HINT = "  To show every block, run with -Dkatachi.maxViolations=all, or set maxViolations in assert()."

/** `.gitignore` is the only allowed file, so every `note-N.md` is one `[UnexpectedFile]`. */
private val definition: Architecture = layoutArchitecture { ".gitignore".file() }

private fun treeWithNotes(count: Int = 12): FakeFileSystem = repositoryOf {
    ".gitignore"()
    repeat(count) { index -> "note-$index.md"() }
}

private fun Architecture.failure(
    tree: FakeFileSystem,
    environment: Environment,
    maxViolations: Int? = null,
    vararg checks: ArchitectureProcessorNoArg<List<Violation>>,
): KatachiArchitectureAssertionError = shouldThrow<KatachiArchitectureAssertionError> {
    assertWith(tree, checks.toList(), maxViolations, environment.environment)
}

private fun String.blockCount(): Int = lines().count { it.startsWith("[") }

private fun String.lineAfter(prefix: String): String? {
    val lines = lines()
    val index = lines.indexOfFirst { it.startsWith(prefix) }
    return if (index < 0) null else lines.getOrNull(index + 1)
}

/** -Dkatachi.maxViolations for third-party checks, and the line that tells how to see every violation. */
class MaxViolationsThirdPartySpec : FreeSpec({
    "第三者の check が投げる assertNoErrors にも -Dkatachi.maxViolations が効く" {
        val violations = (1..12).map { UnexpectedFile("note-$it.md", nearby = emptyList()) }
        val printed = mutableListOf<String>()

        val withAll = shouldThrow<KatachiArchitectureAssertionError> {
            violations.assertNoErrors(systemProperty = { "all" }, standardError = { printed += it })
        }.message!!
        val withDefault = shouldThrow<KatachiArchitectureAssertionError> {
            violations.assertNoErrors(systemProperty = { null }, standardError = { printed += it })
        }.message!!

        withAll.blockCount() shouldBe 12
        withAll shouldNotContain "Showing first"
        withDefault.blockCount() shouldBe DEFAULT_MAX_VIOLATIONS
        withDefault shouldContain "Showing first 10 (2 more)"
        printed.shouldBeEmpty()
    }

    "打ち切り行の直後に全件を出す方法の行が出る" {
        val env = Environment(null)

        val message = definition.failure(treeWithNotes(), env).message!!

        message.lineAfter("Showing first 10 (2 more)") shouldBe HINT
    }
})

package me.tbsten.katachi.intellij.data

import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.data.generate.GenerationListener
import me.tbsten.katachi.intellij.data.generate.GenerationSession
import me.tbsten.katachi.intellij.data.generate.TemplateRunStatus
import me.tbsten.katachi.intellij.data.generate.parseTemplateOutput
import me.tbsten.katachi.intellij.model.ConflictChoice
import me.tbsten.katachi.intellij.model.ConflictQuestion
import me.tbsten.katachi.intellij.model.GeneratedFile
import me.tbsten.katachi.intellij.model.GenerationFailure
import me.tbsten.katachi.intellij.model.GenerationItemResult
import me.tbsten.katachi.intellij.model.GradleFailure
import me.tbsten.katachi.intellij.model.WrittenKind
import me.tbsten.katachi.intellij.presentation.OnExistingChoice
import me.tbsten.katachi.intellij.testing.FakeFileSystem
import me.tbsten.katachi.intellij.testing.FakeGradleTaskRunner
import me.tbsten.katachi.intellij.testing.FakeRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Generation sessions over the output real katachi prints: collisions, missing and unknown arguments. */
class RealKatachiGenerationContractTest : RealKatachiContractTestBase() {
    @Test
    fun `実際の衝突出力から既存ファイルを読む`() {
        val status = parseTemplateOutput(realOutput("conflict-fail")).status as? TemplateRunStatus.Failed ?: throw AssertionError()
        assertEquals(listOf(probeService), status.conflicting)
    }

    @Test
    fun `実際の必須引数の欠落はkatachiの失敗本文として読み衝突にしない`() {
        // "name" moved from a required parameter to a required capture (design draft section 1),
        // so the missing-value message is now about a capture, not a parameter.
        val status = parseTemplateOutput(realOutput("missing-required-arg")).status as? TemplateRunStatus.Failed ?: throw AssertionError()
        assertNull(status.conflicting)
        assertTrue(status.body.first(), status.body.first().startsWith("The run gave no value for capture name"))
        assertTrue(status.body.any { "--arg name=<name>" in it })
    }

    @Test
    fun `実際の知らないarg名はkatachiのまとめまで届かずプロセッサの拒否に分類する`() = runBlocking {
        // An unknown `--arg template=` specifier is now caught and reported as this processor's
        // own `[FAILED]` (undeclaredArgNamesOf), not an uncaught crash -- so the "unreached katachi"
        // scenario is reproduced with the old, now-removed `roleName` key instead: a genuinely
        // unrecognised `--arg` name still crashes before any processor runs (checkNoUnknownArgs).
        //
        // TODO(template-per-file #19): this reuses the removed `roleName=` key to reach that crash,
        // which the IDE itself never sends any more -- it is not representative of what a real IDE
        // run can still hit (e.g. `--arg template=` naming a template a stale definition dropped).
        // A `real-jvm-*` fixture for that scenario still needs recording; left as a TODO since it
        // needs a real `katachiTemplate` run against a definition edited between two loads, which
        // this pass did not have the fixture-recording time for.
        val output = parseTemplateOutput(realOutput("unknown-arg"))
        assertFalse(output.reachedKatachi)
        assertEquals(TemplateRunStatus.Missing, output.status)

        val result = runOne("unknown-arg")
        val failure = ((result as? GenerationItemResult.Failed)?.failure as? GenerationFailure.NotReached)?.failure
        val rejected = failure as? GradleFailure.ProcessorRejected ?: throw AssertionError("$result")
        assertEquals("me.tbsten.katachi.processor.KatachiUnknownProcessorArgException", rejected.exceptionClassName)
        assertTrue(rejected.details.first().startsWith("Unknown processor argument(s): name, roleName."))
    }

    // ---- the whole generation over real outputs ----

    @Test
    fun `実際の出力で生成セッションが新規と上書きとスキップを見分ける`() = runBlocking {
        assertEquals(GenerationItemResult.Generated(listOf(GeneratedFile(probeService, WrittenKind.New))), runOne("success"))
        assertEquals(GenerationItemResult.Generated(listOf(GeneratedFile(probeService, WrittenKind.Overwritten))), runOne("overwrite"))
        assertEquals(GenerationItemResult.Skipped(listOf(probeService)), runOne("skip"))
    }

    @Test
    fun `実際の衝突出力で生成セッションが衝突を尋ね上書きなら同じ1件をoverwriteで再実行する`() = runBlocking {
        val asked = mutableListOf<ConflictQuestion>()
        val runner = FakeGradleTaskRunner { _, index ->
            val name = if (index == 0) "conflict-fail" else "overwrite"
            FakeRun(realOutput(name), outcomeOf(name))
        }
        val report = GenerationSession(runner, FakeFileSystem()) { question ->
            asked += question
            ConflictChoice.Overwrite
        }.run(listOf(probeItem()), OnExistingChoice.Fail, object : GenerationListener {})

        assertEquals(listOf(probeService), asked.single().existing)
        assertEquals(listOf("fail", "overwrite"), runner.requests.map { request -> request.tasks.single().args.first { it.first == "onExisting" }.second })
        assertEquals(GenerationItemResult.Generated(listOf(GeneratedFile(probeService, WrittenKind.Overwritten))), report.items.single().result)
    }

    @Test
    fun `実際の必須引数の欠落で生成セッションはkatachiの失敗として止まる`() = runBlocking {
        val result = runOne("missing-required-arg") as? GenerationItemResult.Failed ?: throw AssertionError()
        val body = (result.failure as? GenerationFailure.Katachi)?.body ?: throw AssertionError("${result.failure}")
        assertTrue(body.first().contains("The run gave no value for capture name"))
    }
}

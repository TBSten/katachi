package me.tbsten.katachi.intellij.data.generate

import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.model.LoadFailure
import me.tbsten.katachi.intellij.presentation.entry.LedgerEntry
import me.tbsten.katachi.intellij.testing.underRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Single-file generation when the definition, Gradle or the IDE fails it. */
class SingleFileGenerationFailureTest : SingleFileGenerationTestBase() {
    @Test
    fun `作り直した定義で出力先が変わったら失敗の理由を出す`() {
        val moved = controller.copy(template = controller.template.copy(detail = controller.template.detail?.let { detail ->
            detail.copy(files = detail.files.map { it.copy(pattern = it.pattern.replace("controller/", "api/")) })
        }))
        reloaded = { reloadedWith(listOf(moved)) }

        val result = run()

        val newTarget = underRoot("src/main/kotlin/com/example/api/user/UserController.kt")
        assertEquals(SingleFileGenerationResult.Failed(EntryGenerationFailure.TargetMoved(newTarget)), result)
        assertTrue(runner.requests.isEmpty())
    }

    // covers: 論点16
    @Test
    fun `Gradle が失敗したら仮の中身と台帳の失敗が残り理由を出す`() {
        build = { failure }

        val result = run()

        assertTrue(result.toString(), result is SingleFileGenerationResult.Failed && result.failure is EntryGenerationFailure.Katachi)
        assertEquals(effects.documents.getValue(target), fs.readText(target))
        val entry = ledger.entryOf(target)
        assertTrue(entry.toString(), entry is LedgerEntry.Failed && entry.command.contains("--arg template=api.Controller"))
        assertEquals(1, effects.failures.size)
    }

    // covers: 論点16
    @Test
    fun `properties で Gradle が失敗した後に同じファイルでやり直せる`() {
        val properties = underRoot("src/main/kotlin/com/example/controller/user/User.properties")
        reloaded = { GenerationCatalogReload.Failed(LoadFailure.Cancelled) }
        run(request(properties))

        assertEquals(TargetState.OwnProvisional, runBlocking { generation.checkTarget(properties) })
        val retried = run(request(properties))
        assertTrue(retried.toString(), retried is SingleFileGenerationResult.Failed)
        assertEquals(2, catalog.reloads.size)
    }

    @Test
    fun `生成中のファイルには2本目を走らせない`() {
        ledger.markGenerating(target, controller.id, "./gradlew")

        assertEquals(TargetState.HasContent, runBlocking { generation.checkTarget(target) })
    }

    @Test
    fun `IDE がディレクトリを作れなければ何も書かずに理由を出す`() {
        effects.failing = setOf("mkdirs")

        val result = run()

        assertEquals(SingleFileGenerationResult.Failed(EntryGenerationFailure.Ide(EntryIdeAction.CREATE_DIRECTORIES)), result)
        assertFalse(fs.exists(target))
        assertEquals(null, ledger.entryOf(target))
        assertTrue(catalog.reloads.isEmpty())
    }

    @Test
    fun `出力先の決まらないテンプレートは仮のファイルを作らず onExisting=fail で走らせ書いたファイルを開く`() {
        build = { success(target to generated) }

        val result = run(request().copy(target = null))

        assertEquals(SingleFileGenerationResult.Generated(listOf(target)), result)
        assertFalse(effects.log.contains("provisional"))
        assertEquals("fail", runner.requests.single().tasks.single().args.single { it.first == "onExisting" }.second)
        assertEquals(listOf(target), effects.base.opened)
    }
}

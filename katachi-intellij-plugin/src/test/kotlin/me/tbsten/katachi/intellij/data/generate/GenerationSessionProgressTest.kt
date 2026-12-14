package me.tbsten.katachi.intellij.data.generate

import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.model.ConflictChoice
import me.tbsten.katachi.intellij.model.ConflictQuestion
import me.tbsten.katachi.intellij.model.GenerationItemResult
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.presentation.OnExistingChoice
import me.tbsten.katachi.intellij.testing.FakeGradleTaskRunner
import me.tbsten.katachi.intellij.testing.module
import org.junit.Assert.assertEquals
import org.junit.Test

/** What a generation session reports while it runs, and how it groups items into katachiTemplate runs. */
class GenerationSessionProgressTest : GenerationSessionTestBase() {
    @Test
    fun `出力の行とタスク名と各件の開始と終了を知らせる`() = runBlocking {
        val runner = FakeGradleTaskRunner(fs) { _, _ -> output("new").copy(tasks = listOf(":arch-a:katachiTemplate")) }
        val events = mutableListOf<String>()
        session(runner).run(
            items.take(2),
            OnExistingChoice.Fail,
            object : GenerationListener {
                override fun onItemStarted(index: Int) {
                    events += "start $index"
                }

                override fun onTask(taskPath: String) {
                    events += taskPath
                }

                override fun onItemFinished(index: Int, result: GenerationItemResult) {
                    events += "finish $index"
                }
            },
        )
        assertEquals(listOf("start 0", ":arch-a:katachiTemplate", "finish 0", "start 1", ":arch-a:katachiTemplate", "finish 1"), events)
    }

    @Test
    fun `1つのitemに複数のtemplateIdsをまとめれば実行は1回だけで両方の行に結果が届く`() = runBlocking {
        val runner = FakeGradleTaskRunner(fs) { _, _ -> output("new") }
        val multi = multiItem()
        val report = session(runner).run(listOf(multi), OnExistingChoice.Fail, silent)
        assertEquals(1, runner.requests.size)
        val item = report.items.single()
        assertEquals(multi.templateIds, item.templateIds)
        val result = item.result as? GenerationItemResult.Generated ?: throw AssertionError("${item.result}")
        assertEquals(2, result.files.size)
    }

    @Test
    fun `複数templateIdsのitemの衝突の質問は1回だけで両方をまとめて示す`() = runBlocking {
        val runner = FakeGradleTaskRunner(fs) { _, index -> if (index == 0) failed("conflict") else output("overwrite") }
        val multi = multiItem()
        val questions = mutableListOf<ConflictQuestion>()
        session(runner) { questions += it; ConflictChoice.Overwrite }.run(listOf(multi), OnExistingChoice.Fail, silent)
        assertEquals(1, questions.size)
        assertEquals(multi.templateIds, questions.single().templateIds)
    }

    @Test
    fun `別モジュールのitemはそれぞれ別々にkatachiTemplateを実行する`() = runBlocking {
        val archB = module(":arch-b")
        val runner = FakeGradleTaskRunner(fs) { _, _ -> output("new") }
        val itemB = item("Service").let { it.copy(module = archB, templateIds = listOf(TemplateId(archB.id, "data.Service"))) }
        session(runner).run(listOf(item("Repository"), itemB), OnExistingChoice.Fail, silent)
        assertEquals(listOf(":arch-a:katachiTemplate", ":arch-b:katachiTemplate"), runner.requests.map { it.tasks.single().taskPath })
    }
}

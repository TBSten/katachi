package me.tbsten.katachi.intellij.data

import me.tbsten.katachi.intellij.data.generate.GenerationItem
import me.tbsten.katachi.intellij.data.generate.GenerationListener
import me.tbsten.katachi.intellij.data.generate.GenerationSession
import me.tbsten.katachi.intellij.data.gradle.GradleRunOutcome
import me.tbsten.katachi.intellij.model.ConflictChoice
import me.tbsten.katachi.intellij.model.GenerationItemResult
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.TemplateDetailModel
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.presentation.OnExistingChoice
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.FakeFileSystem
import me.tbsten.katachi.intellij.testing.FakeGradleTaskRunner
import me.tbsten.katachi.intellij.testing.FakeRun
import org.junit.Assert.assertEquals
import java.nio.file.Path
import java.nio.file.Paths

abstract class RealKatachiContractTestBase {
    internal val root: Path = Paths.get("/work/sample jvm")

    internal val definition = KatachiModule(":architecture-test", root.resolve("architecture-test"), root, "katachi-sample-jvm")

    /** The service file the real `katachiTemplate --arg name=IdePluginProbe` runs wrote. */
    internal val probeService = root.resolve("src/main/kotlin/com/example/service/IdePluginProbeService.kt")

    internal fun detailOf(fixture: String, roleName: String): TemplateDetailModel =
        ContractFixtures.templates(fixture).single { it.roleName == roleName }.detail ?: throw AssertionError("$roleName has no detail")

    /** [detailOf], but by the complete specifier: needed once a role has more than one template. */
    internal fun detailByTemplate(fixture: String, template: String): TemplateDetailModel =
        ContractFixtures.templates(fixture).single { it.template == template }.detail ?: throw AssertionError("$template has no detail")

    internal fun realOutput(name: String): List<String> = ContractFixtures.outputLines("real-jvm-$name", root)

    internal fun outcomeOf(name: String): GradleRunOutcome =
        if (ContractFixtures.exitCode("real-jvm-$name") == 0) GradleRunOutcome.Succeeded else GradleRunOutcome.Failed

    internal fun probeItem() = GenerationItem(
        templateIds = listOf(TemplateId(definition.id, "domain.Service")),
        module = definition,
        args = listOf("template" to "domain.Service", "name" to "IdePluginProbe"),
        expectedPaths = listOf(probeService),
    )

    internal suspend fun runOne(name: String): GenerationItemResult {
        val runner = FakeGradleTaskRunner { _, _ -> FakeRun(realOutput(name), outcomeOf(name)) }
        val report = GenerationSession(runner, FakeFileSystem()) { ConflictChoice.Stop }
            .run(listOf(probeItem()), OnExistingChoice.Fail, object : GenerationListener {})
        assertEquals(":architecture-test:katachiTemplate", runner.requests.single().tasks.single().taskPath)
        return report.items.single().result
    }
}

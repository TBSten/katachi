package me.tbsten.katachi.intellij

import com.intellij.driver.sdk.openToolWindow
import com.intellij.driver.sdk.singleProject
import com.intellij.driver.sdk.waitFor
import com.intellij.driver.sdk.waitForIndicators
import com.intellij.driver.sdk.waitForProjectOpen
import com.intellij.ide.starter.driver.engine.runIdeWithDriver
import com.intellij.ide.starter.models.TestCase
import com.intellij.ide.starter.project.LocalProjectInfo
import com.intellij.ide.starter.runner.Starter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Paths
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Generating from the tool window leaves no error in the IDE's log.
 *
 * Several templates generated at once run one Gradle build right after another. The platform
 * finishes a build's Run tab on the EDT after the build has ended (it folds the "... finished"
 * line), and a next build started too early reuses that tab and disposes its console first, which
 * the platform reports as an error (a NullPointerException in
 * `ExternalSystemRunConfiguration.foldGreetingOrFarewell`). The generation itself succeeds, so
 * only the IDE's log shows it.
 *
 * sample/jvm already has two templates (Service, Controller), so the copy it runs on gets one more
 * (on the Repository role, [addTemplates]) to make three, and the generation is repeated, as the
 * error depends on the order in which the EDT runs things.
 */
class GenerationIdeErrorsTest : GenerationIdeErrorsTestBase() {
    @Test
    fun `複数のテンプレートを続けて生成してもIDEにエラーが出ない`() {
        keepStarterFilesUnder(workDir.resolve("starter"))
        val repository = copyOfRepository(sample, workDir)
        addTemplates(repository.resolve("sample/jvm"))
        val ide = SmokeProduct.ideInfo { appBundleOf(ideHome, workDir) }
        val context = Starter.newContext("katachiGenerationIdeErrors", TestCase(ide, LocalProjectInfo(repository.resolve("sample/jvm"))), false)
            .apply { pluginConfigurator.installPluginFromPath(Paths.get(System.getProperty("path.to.build.plugin"))) }
            .also { SmokeProduct.prepare(it) }
            .applyVMOptionsPatch {
                addSystemProperty("katachi.debugBridge", true)
                SmokeProduct.patch(this)
            }
        val testHome = context.paths.testHome

        context.runIdeWithDriver(runTimeout = 40.minutes).useDriverAndCloseIde {
            waitForProjectOpen(5.minutes)
            val ideProject = singleProject()
            waitForIndicators(ideProject, 15.minutes)

            openToolWindow("katachi")
            val bridge = service(GenerationBridgeRef::class, ideProject)
            waitFor("the templates", timeout = 10.minutes, interval = 2.seconds, errorMessage = { bridge.describeState() }) {
                val state = bridge.describeState()
                TEMPLATES.all { "template=$it" in state }
            }
            val errorsBefore = ideErrorsUnder(testHome)

            repeat(ROUNDS) { round ->
                TEMPLATES.forEach { assertTrue(bridge.checkAndFill(it, argsOf(it, round)), bridge.describeState()) }
                bridge.generate()
                waitFor("generation $round to finish", timeout = 10.minutes, interval = 1.seconds, errorMessage = { bridge.describeState() }) {
                    "generation=finished" in bridge.describeState()
                }
                val state = bridge.describeState()
                assertTrue(TEMPLATES.all { "result=$it:Generated" in state }, state)
                // Leaves the result, so that the next round checks the rows again.
                bridge.uncheckAll()
            }
            // What the platform leaves on the EDT after the last build (the Run tab's folding) runs by then.
            Thread.sleep(5_000)

            val newErrors = ideErrorsUnder(testHome).drop(errorsBefore.size)
                .filterNot { entry -> ERROR_CONTEXT.any { it in entry.lineSequence().first() } }
                .filterNot { entry -> UNRELATED_ERRORS.any { it in entry } }
            assertEquals(emptyList<String>(), newErrors, "The IDE logged errors while generating:\n" + newErrors.joinToString("\n\n"))
        }
    }
}

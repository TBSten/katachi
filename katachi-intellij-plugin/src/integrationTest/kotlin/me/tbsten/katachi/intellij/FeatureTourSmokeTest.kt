package me.tbsten.katachi.intellij

import com.intellij.driver.sdk.openFile
import com.intellij.driver.sdk.waitFor
import org.junit.jupiter.api.Test
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** KATACHI-576: takes one screenshot per feature of the plugin on a real IDE. Screenshots only, never merge. */
class FeatureTourSmokeTest {
    private val ide = SmokeIde("feature-tour")

    @Test
    fun `KATACHI-576 機能ごとの画面を撮る`() {
        val project = ide.prepareCopy { it.resolve(SCRIPT).writeText(SCRIPT_TEXT) }
        val service = project.resolve(SERVICE).toString()
        val role = project.resolve(ROLE).toString()
        ide.run(project) { _, bridge ->
            // The gutter of a source file, and its menu.
            openFile(SERVICE, waitForCodeAnalysis = false)
            waitForSmoke("the ◆ on HealthService", bridge, service, timeout = 15.minutes) { "mark=" in bridge.describeGutter(service) }
            Thread.sleep(5_000)
            bridge.shot(ide.screenshots, "3a-gutter")
            println(bridge.describeGutter(service))
            runCatching {
                val line = bridge.describeGutter(service).lines().first { it.startsWith("mark=") }.removePrefix("mark=").substringBefore('|').toInt()
                println("screenshot " + bridge.screenshotGutterMenu(service, line, ide.screenshots.resolve("3b-gutter-menu.png").toString()))
            }.onFailure { println("gutter menu: $it") }

            // The definition file: its ◆ and Code Vision.
            runCatching {
                openFile(ROLE, waitForCodeAnalysis = false)
                runCatching {
                    waitFor("the Code Vision of ServiceRole.kt", timeout = 5.minutes, interval = 3.seconds) {
                        bridge.describeDefinitionGutter(role).lines().any { it.startsWith("lens=") }
                    }
                }
                Thread.sleep(5_000)
                bridge.shot(ide.screenshots, "2-definition")
            }.onFailure { println("definition: $it") }

            // A *.katachi.kts.
            runCatching {
                openFile(SCRIPT, waitForCodeAnalysis = false)
                Thread.sleep(90_000)
                bridge.shot(ide.screenshots, "4-script")
            }.onFailure { println("script: $it") }

            // The tool window.
            runCatching {
                openFile(SERVICE, waitForCodeAnalysis = false)
                println(bridge.performAction("katachi.GenerateFromTemplate"))
                runCatching {
                    waitFor("the katachi tool window is ready", timeout = 3.minutes, interval = 3.seconds) { "phase=Ready" in bridge.describeState() }
                }
                Thread.sleep(5_000)
                bridge.shot(ide.screenshots, "1-tool-window")
            }.onFailure { println("tool window: $it") }
        }
    }

    private companion object {
        const val SERVICE = "src/main/kotlin/com/example/service/HealthService.kt"
        const val ROLE = "architecture-test/src/test/kotlin/com/example/domain/ServiceRole.kt"
        const val SCRIPT = "setup.katachi.kts"
        const val SCRIPT_TEXT = "// setup.katachi.kts\ndefaultPackage = \"com.example.app\"\n\nexecuteCommands(\n    katachi.doctor.lang(ja),\n    katachi.scaffold.`test-framework`(kotest),\n)\n"
    }
}

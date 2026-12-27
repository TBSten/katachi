package me.tbsten.katachi.intellij

import com.intellij.driver.sdk.openFile
import org.junit.jupiter.api.Test
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Temporary (KATACHI-598): pictures of the gutter menu for the pull request. Not merged. */
class MenuTourEnglishSmokeTest {
    @Test
    fun `tour in English`() = MenuTour("menu-tour-en", japanese = false).run()
}

class MenuTourJapaneseSmokeTest {
    @Test
    fun `tour in Japanese`() = MenuTour("menu-tour-ja", japanese = true).run()
}

private class MenuTour(name: String, japanese: Boolean) {
    private val ide = SmokeIde(name, japanese)

    fun run() {
        val project = ide.prepareCopy { copy ->
            copy.resolve(PROBE).writeText("package com.example.service\n\nimport com.example.model.Health\n\ninternal class ProbeService\n\nclass HealthCache {\n    val latest: Health? = null\n}\n")
            ide.answerVcsAddSilently(copy)
        }
        val health = project.resolve(SERVICE)
        val probe = project.resolve(PROBE)
        val role = project.resolve(ROLE)
        ide.run(project) { _, bridge ->
            fun marks(path: String) = bridge.describeGutter(path).lines().filter { it.startsWith("mark=") }
            fun menus(path: String, name: String) = marks(path).forEach { mark ->
                val line = mark.removePrefix("mark=").substringBefore('|').toInt()
                println("MENU $name $mark\n" + bridge.clickGutter(path, line))
                println("MENU shot " + bridge.screenshotGutterMenu(path, line, ide.screenshots.resolve("$name-line$line.png").toString()))
            }
            openFile(SERVICE, waitForCodeAnalysis = false)
            waitForSmoke("the marks on HealthService", bridge, health.toString(), timeout = 15.minutes) { "katachi: Domain.Service — " in bridge.describeGutter(health.toString()) }
            Thread.sleep(5_000)
            bridge.shot(ide.screenshots, "1-health")
            menus(health.toString(), "1-health")

            openFile(PROBE, waitForCodeAnalysis = false)
            waitForSmoke("the marks on ProbeService", bridge, probe.toString(), timeout = 5.minutes) { marks(probe.toString()).size > 1 }
            Thread.sleep(5_000)
            bridge.shot(ide.screenshots, "2-probe")
            menus(probe.toString(), "2-probe")

            openFile(ROLE, waitForCodeAnalysis = false)
            waitForSmoke("the marks on ServiceRole", bridge, role.toString(), timeout = 5.minutes) { "katachi: Domain.Service" in bridge.describeDefinitionGutter(role.toString()) }
            Thread.sleep(5_000)
            bridge.shot(ide.screenshots, "3-role")
            runCatching { menus(role.toString(), "3-role") }.onFailure { println("MENU $it") }

            openFile(SERVICE, waitForCodeAnalysis = false)
            health.writeText(health.readText() + "\n// a note\n")
            bridge.refreshFromDisk()
            runCatching {
                waitForSmoke("a stale mark", bridge, health.toString(), timeout = 1.minutes, interval = 2.seconds) {
                    bridge.refreshFromDisk()
                    bridge.describeGutter(health.toString()).let { "(stale)" in it || "変更の前" in it }
                }
            }.onFailure { println("MENU $it") }
            menus(health.toString(), "4-stale")
        }
    }

    private companion object {
        const val SERVICE = "src/main/kotlin/com/example/service/HealthService.kt"
        const val PROBE = "src/main/kotlin/com/example/service/ProbeService.kt"
        const val ROLE = "architecture-test/src/test/kotlin/com/example/domain/ServiceRole.kt"
    }
}

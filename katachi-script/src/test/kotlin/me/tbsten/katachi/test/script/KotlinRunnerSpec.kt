package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText
import me.tbsten.katachi.script.internal.ProcessLauncher
import me.tbsten.katachi.script.internal.ScriptContext
import me.tbsten.katachi.script.internal.runScript

/**
 * `katachi <file>.katachi.kts` starts `kotlinr` when it is on PATH and `kotlin` otherwise (KATACHI-562): Kotlin 2.4.20 renamed
 * the runner, and the old name prints a deprecation warning on every run. `bin/katachi` makes the same choice (WrapperArgsSpec).
 */
class KotlinRunnerSpec : FreeSpec({
    val project = createTempDirectory("katachi-script-").also { it.resolve("setup.katachi.kts").writeText("println(1)") }

    fun pathWith(vararg runners: String): String = createTempDirectory("katachi-runner-").also { dir ->
        runners.forEach { name -> dir.resolve(name).apply { writeText("#!/bin/sh\n"); toFile().setExecutable(true) } }
    }.toString()

    fun runnerOn(path: String, windows: Boolean = false): String {
        val started = mutableListOf<List<String>>()
        val launcher = object : ProcessLauncher {
            override fun launch(command: List<String>, extraEnv: Map<String, String>, cwd: Path): Int {
                started += command
                return 0
            }
        }
        runScript(listOf("setup.katachi.kts"), ScriptContext(project, mapOf("PATH" to path), {}, {}, launch = launcher, windows = windows))
        return started.single().first()
    }

    "PATH に kotlinr があれば kotlinr で起動する" {
        runnerOn(pathWith("kotlinr")) shouldBe "kotlinr"
    }

    "kotlinr と kotlin の両方があれば kotlinr で起動する" {
        runnerOn(pathWith("kotlinr", "kotlin")) shouldBe "kotlinr"
    }

    "kotlinr が無い古い Kotlin では kotlin で起動する" {
        runnerOn(pathWith("kotlin")) shouldBe "kotlin"
    }

    "どちらも PATH に無ければ kotlin で起動を試みる（入れ方の案内は起動の失敗で出る）" {
        runnerOn(pathWith()) shouldBe "kotlin"
    }
})

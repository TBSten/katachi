package me.tbsten.katachi.test.report

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import me.tbsten.katachi.test.check.repositoryOf
import me.tbsten.katachi.test.dsl.files.FakeFileSystem

/** The fake repository `assertWith` walks, at `/repo`, with [extra] files nothing allows. */
private fun repository(vararg extra: String): FakeFileSystem = repositoryOf {
    "README.md"()
    for (path in extra) path()
}

/** A directory of the spec's own on the real disk, gone again however [block] ends. */
internal fun withTempSarifDirectory(block: (File) -> Unit) {
    val directory = Files.createTempDirectory("katachi-sarif").toFile()
    try {
        block(directory)
    } finally {
        directory.deleteRecursively()
    }
}

/** A JVM of its own running [SarifTestJvm] over a repository holding [extraFile], as a Test task forks one. */
internal fun testJvm(extraFile: String, target: File): Process =
    ProcessBuilder(
        File(System.getProperty("java.home"), "bin/java").path,
        "-Dkatachi.report.sarif=${target.path}",
        "-cp",
        System.getProperty("java.class.path"),
        SarifTestJvm::class.java.name,
        extraFile,
    ).redirectErrorStream(true).start()

/** Waits for this JVM, which must end by itself with status 0, and answers with what it printed. */
internal fun Process.finish(): String {
    val printed = inputStream.bufferedReader().readText()
    withClue(printed) {
        waitFor(1, TimeUnit.MINUTES) shouldBe true
        exitValue() shouldBe 0
    }
    return printed
}

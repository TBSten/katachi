package me.tbsten.katachi.intellij.data.sarif

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import me.tbsten.katachi.intellij.data.NioProjectFileSystem
import me.tbsten.katachi.intellij.data.gradle.GradleRunListener
import me.tbsten.katachi.intellij.data.gradle.GradleRunOutcome
import me.tbsten.katachi.intellij.data.gradle.GradleRunRequest
import me.tbsten.katachi.intellij.data.gradle.GradleTaskRunner
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.testing.SarifResult
import me.tbsten.katachi.intellij.testing.sarifText
import org.junit.After
import java.nio.file.Files
import java.nio.file.Path
import java.util.Collections

abstract class ViolationsStoreTestBase {
    internal val root: Path = Files.createTempDirectory("katachi-violations").toRealPath()

    internal val arch = KatachiModule(":arch", root.resolve("arch"), root, "project")

    internal val reports = arch.directory.resolve("build/reports/katachi")

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    internal val missing = Collections.synchronizedList(mutableListOf<String>())

    /** What each `:arch:test` does: runs [block] against the reports directory, after deleting it as katachi's test task does. */
    internal class Checks(val reports: Path) : GradleTaskRunner {
        val requests = Collections.synchronizedList(mutableListOf<GradleRunRequest>())
        var block: suspend () -> GradleRunOutcome = { GradleRunOutcome.Succeeded }

        /** The output lines the run prints before [block] decides. */
        var output: List<String> = emptyList()

        override suspend fun run(request: GradleRunRequest, listener: GradleRunListener): GradleRunOutcome {
            requests += request
            reports.toFile().deleteRecursively()
            output.forEach(listener::onLine)
            return block()
        }
    }

    internal val checks = Checks(reports)

    internal val errors = Collections.synchronizedList(mutableListOf<String>())

    internal val order = Collections.synchronizedList(mutableListOf<String>())

    internal fun store(
        retryDelayMillis: Long = 50,
        listSarif: (Path) -> List<Path> = ::sarifFilesOf,
        beforeRead: (KatachiModule) -> Unit = {},
    ) = ViolationsStore(
        scope = scope,
        runner = checks,
        fileSystem = NioProjectFileSystem,
        modules = { listOf(arch) },
        listSarif = listSarif,
        retryDelayMillis = retryDelayMillis,
        onSarifMissing = { missing += it.gradlePath },
        beforeRead = beforeRead,
        onError = { message, cause -> errors += "$message: ${cause::class.simpleName}" },
    )

    internal fun write(relative: String, text: String): Path = reports.resolve(relative).also {
        Files.createDirectories(it.parent)
        Files.writeString(it, text)
    }

    internal fun sarif(vararg uris: String) = sarifText(root, uris.map { SarifResult("UnexpectedFile", it) })

    @After
    fun tearDown() {
        scope.cancel()
        root.toFile().deleteRecursively()
    }
}

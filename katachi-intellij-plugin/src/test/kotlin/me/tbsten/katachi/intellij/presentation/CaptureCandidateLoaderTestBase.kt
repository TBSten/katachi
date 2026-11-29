package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import me.tbsten.katachi.intellij.data.placement.DirectoryLister
import me.tbsten.katachi.intellij.data.placement.PathPattern
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.module
import java.nio.file.Path
import java.nio.file.Paths

abstract class CaptureCandidateLoaderTestBase {
    internal val edt = ManualDispatcher()

    internal val io = ManualDispatcher()

    internal val scopeJob = Job()

    internal val root: Path = Paths.get("/work")

    internal val field = FieldId(TemplateId(module().id, "t"), "feature")

    internal val pattern = PathPattern.parse("\${area}/\${feature}/src/\${name}.kt") ?: throw AssertionError()

    internal var gate = CompletableDeferred<Unit>().also { it.complete(Unit) }

    internal val reads = mutableListOf<Path>()

    internal val loaded = mutableListOf<Pair<FieldId, CandidateList?>>()

    internal val failures = mutableListOf<Throwable>()

    internal var lister = DirectoryLister { directory ->
        reads.add(directory)
        when (directory.fileName.toString()) {
            "app" -> listOf("home", "settings")
            "lib" -> listOf("core")
            else -> emptyList()
        }
    }

    internal fun loader() = CaptureCandidateLoader(
        scope = CoroutineScope(edt + scopeJob),
        lister = { directory -> lister.childDirectories(directory) },
        ioContext = io,
        settle = { gate.await() },
        onFailure = { failures += it },
        onLoaded = { id, list -> loaded += id to list },
    )

    internal fun request(area: String? = "app", name: String? = null) = CandidateRequest(
        field, pattern, "feature", listOfNotNull(area?.let { "area" to it }, name?.let { "name" to it }).toMap(), root,
    )

    internal fun drain() {
        while (edt.pending + io.pending > 0) {
            edt.runAll()
            io.runAll()
        }
    }
}

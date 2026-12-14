package me.tbsten.katachi.intellij.ide

import kotlinx.coroutines.CancellationException
import com.intellij.openapi.util.io.NioFiles
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import me.tbsten.katachi.intellij.data.gradle.GradleRunListener
import me.tbsten.katachi.intellij.data.gradle.GradleRunOutcome
import me.tbsten.katachi.intellij.data.gradle.GradleRunRequest
import me.tbsten.katachi.intellij.data.gradle.GradleTaskRunner
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.testing.ContractFixtures
import java.nio.file.Files
import java.nio.file.Path
import java.util.Collections

/**
 * A Gradle that "loads" by writing the contract JSON into the module and "generates" by writing the
 * files a plan or the contract output names, then printing them with [root] in place of the token.
 *
 * Loads answer, in order: [loads] (a change of the definitions between loads), else the module's
 * contract fixture ([fixtureOf]). Generations answer, in order: [plans] (files decided from the
 * template and args, which may fail or wait on a gate), else the contract output `output/<name>.log`
 * of [generations], else `new`.
 */
internal class DiskGradleRunner(private val root: Path) : GradleTaskRunner {
    val requests: MutableList<GradleRunRequest> = Collections.synchronizedList(mutableListOf())

    /** The contract output (`output/<name>.log`) each `katachiTemplate` run answers with, in order. */
    val generations: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** What each load answers with, in order; once empty, the module's fixture. */
    val loads: MutableList<LoadAnswer> = Collections.synchronizedList(mutableListOf())

    /** The generations answered before [generations], in order. */
    val plans: MutableList<PlannedGeneration> = Collections.synchronizedList(mutableListOf())

    /** What each check (`:<module>:test`) does, in order; once empty, a check writes nothing and succeeds. */
    val checks: MutableList<PlannedCheck> = Collections.synchronizedList(mutableListOf())

    /** The `definition.json` a module answers the definition task with, by the module's directory name. */
    val definitionOf: MutableMap<String, String> = Collections.synchronizedMap(mutableMapOf())

    /**
     * The contract JSON (`json/<name>.json`) a module answers a load with, by the module's directory
     * name (`arch-a` for `:arch-a`); the module's own name when absent.
     */
    val fixtureOf: MutableMap<String, String> = Collections.synchronizedMap(mutableMapOf())

    /**
     * The directory names of the modules katachi 0.2.x installed: they have no `katachiInternalDefinitionJson`, so
     * that task fails the way Gradle fails an unknown one ("Task '...' not found in project ':arch'").
     */
    val withoutDefinitionTask: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /**
     * The directory the contract output's `file:///__ROOT__` stands for: [root] unless a test's
     * project root is below it (a copied sample in a module directory, say).
     */
    @Volatile var contractRoot: Path = root

    /** When set, a generation of [generations] suspends here after printing, so a test can close the project mid-run. */
    @Volatile var gate: CompletableDeferred<Unit>? = null

    /** Completes once a generation of [generations] is waiting on [gate]. */
    val reachedGate: CompletableDeferred<Unit> = CompletableDeferred()

    @Volatile var cancelled: Boolean = false
        private set

    /** The requests that ran a generation (`katachiTemplate`). */
    val generationRequests: List<GradleRunRequest> get() = synchronized(requests) { requests.filterNot { isLoad(it) || isCheck(it) } }

    /** The requests that ran a check (`:<module>:test`). */
    val checkRequests: List<GradleRunRequest> get() = synchronized(requests) { requests.filter(::isCheck) }

    /** The requests that ran a load of the definitions. */
    val loadRequests: List<GradleRunRequest> get() = synchronized(requests) { requests.filter(::isLoad) }

    override suspend fun run(request: GradleRunRequest, listener: GradleRunListener): GradleRunOutcome {
        requests += request
        return when {
            isLoad(request) -> load(request, listener)
            isCheck(request) -> check(request, listener)
            else -> generate(request, listener)
        }
    }

    private fun isLoad(request: GradleRunRequest): Boolean = request.tasks.first().taskPath.let {
        it.endsWith(":${KatachiModule.TEMPLATES_JSON_TASK}") || it.endsWith(":${KatachiModule.DEFINITION_JSON_TASK}")
    }

    private fun isCheck(request: GradleRunRequest): Boolean = request.tasks.first().taskPath.endsWith(":test")

    private suspend fun load(request: GradleRunRequest, listener: GradleRunListener): GradleRunOutcome {
        val first = request.tasks.first()
        if (first.taskPath.endsWith(":${KatachiModule.DEFINITION_JSON_TASK}") && gradleModuleOf(first) in withoutDefinitionTask) {
            listener.onLine("> Configure project :")
            listener.onLine("FAILURE: Build failed with an exception.")
            listener.onLine("* What went wrong:")
            listener.onLine("Task '${KatachiModule.DEFINITION_JSON_TASK}' not found in project ':${gradleModuleOf(first)}'.")
            return GradleRunOutcome.Failed
        }
        val answer = synchronized(loads) { if (loads.isEmpty()) LoadAnswer() else loads.removeAt(0) }
        answer.gate?.let { awaitCancellable(it) }
        if (answer.fails) {
            answer.definitionErrorsJson?.let { text ->
                for (invocation in request.tasks.filter { it.taskPath.endsWith(":${KatachiModule.DEFINITION_JSON_TASK}") }) {
                    writeFakeFile(root.resolve(gradleModuleOf(invocation)).resolve(KatachiModule.DEFINITION_ERRORS_JSON), text)
                }
            }
            gradleFailureLines(request.tasks.first().taskPath).forEach(listener::onLine)
            return GradleRunOutcome.Failed
        }
        for (invocation in request.tasks) {
            val module = gradleModuleOf(invocation)
            if (invocation.taskPath.endsWith(":${KatachiModule.DEFINITION_JSON_TASK}")) {
                val text = answer.definitionJson ?: definitionOf[module] ?: throw AssertionError("no definition.json for $module")
                writeFakeFile(root.resolve(module).resolve(KatachiModule.DEFINITION_JSON), text)
            } else {
                writeFakeFile(root.resolve(module).resolve(KatachiModule.TEMPLATE_DESCRIPTION_JSON), answer.json ?: ContractFixtures.json(fixtureOf[module] ?: module))
            }
        }
        return GradleRunOutcome.Succeeded
    }

    private suspend fun check(request: GradleRunRequest, listener: GradleRunListener): GradleRunOutcome {
        val plan = synchronized(checks) { if (checks.isEmpty()) PlannedCheck(sarif = null) else checks.removeAt(0) }
        try {
            val reports = root.resolve(gradleModuleOf(request.tasks.first())).resolve("build/reports/katachi")
            if (Files.exists(reports)) NioFiles.deleteRecursively(reports)
            listener.onLine("> Task ${request.tasks.first().taskPath}")
            plan.gate?.let { gate ->
                plan.reachedGate.complete(Unit)
                awaitCancellable(gate)
            }
            val sarif = reports.resolve("katachi.sarif")
            plan.partialFirst?.let { partial ->
                writeFakeFile(sarif, partial)
                delay(plan.partialMillis)
            }
            plan.sarif?.let { writeFakeFile(sarif, it) }
            return if (plan.fails) GradleRunOutcome.Failed else GradleRunOutcome.Succeeded
        } finally {
            plan.finished.complete(Unit)
        }
    }

    private suspend fun generate(request: GradleRunRequest, listener: GradleRunListener): GradleRunOutcome {
        val plan = synchronized(plans) { if (plans.isEmpty()) null else plans.removeAt(0) }
        return if (plan != null) runPlan(plan, request, listener) else runContractOutput(request, listener)
    }

    private suspend fun runPlan(plan: PlannedGeneration, request: GradleRunRequest, listener: GradleRunListener): GradleRunOutcome {
        if (plan.fails) {
            gradleFailureLines(request.tasks.first().taskPath).forEach(listener::onLine)
            return GradleRunOutcome.Failed
        }
        val files = request.tasks.flatMap { invocation ->
            val module = gradleModuleOf(invocation)
            plan.files(GenerationCall(module, root.resolve(module), root, invocation.args)).entries.map { (path, text) -> root.resolve(path) to text }
        }
        listener.onLine("> Task ${request.tasks.first().taskPath}")
        listener.onLine("  [template] Generating ${files.size} files under ${root.toUri().toString().removeSuffix("/")}")
        files.forEach { (path, _) -> listener.onLine("  [template] Wrote ${path.toUri()}") }
        listener.onLine("BUILD SUCCESSFUL in 1s")
        plan.gate?.let { gate ->
            plan.reachedGate.complete(Unit)
            awaitCancellable(gate)
        }
        files.forEach { (path, text) -> writeFakeFile(path, text) }
        return GradleRunOutcome.Succeeded
    }

    private suspend fun runContractOutput(request: GradleRunRequest, listener: GradleRunListener): GradleRunOutcome {
        val name = synchronized(generations) { if (generations.isEmpty()) "new" else generations.removeAt(0) }
        val lines = ContractFixtures.outputLines(name, contractRoot)
        lines.forEach(listener::onLine)
        gate?.let { gate ->
            reachedGate.complete(Unit)
            awaitCancellable(gate)
        }
        writeReportedFakeFiles(lines)
        return if (ContractFixtures.exitCode(name) == 0) GradleRunOutcome.Succeeded else GradleRunOutcome.Failed
    }

    private suspend fun awaitCancellable(gate: CompletableDeferred<Unit>) {
        try {
            gate.await()
        } catch (e: CancellationException) {
            cancelled = true
            throw e
        }
    }
}

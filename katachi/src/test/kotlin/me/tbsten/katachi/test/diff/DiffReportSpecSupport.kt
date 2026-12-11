@file:OptIn(ExperimentalKatachiApi::class)

package me.tbsten.katachi.test.diff

import java.io.File
import me.tbsten.katachi.ExperimentalKatachiApi
import java.nio.file.Files
import me.tbsten.katachi.check.KatachiArchitectureAssertionError
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.internal.BaselineEnvironment
import me.tbsten.katachi.check.internal.BaselineRuns
import me.tbsten.katachi.check.internal.assertWith
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.processor.internal.process
import tools.jackson.databind.json.JsonMapper

// The repositories, runs and readings that the DiffReport*Spec files share.

// The summary and the file listings together, for assertions that do not care which file a line is in.
internal fun allMarkdown(out: File): String =
    listOf("diff-report.md", "diff-report.files-in-no-role.md")
        .map(out::resolve)
        .filter(File::exists)
        .joinToString("\n") { it.readText() }

// Long enough for git to pair a moved copy of it up as a rename.
internal const val USE_CASE_SOURCE: String = "class UseCase {\n    fun a() = 1\n    fun b() = 2\n    fun c() = 3\n}\n"

internal class Outputs(val out: File, val summary: String, val markdown: String, val html: String, val json: Any?, val yaml: String)

// Every format of one report, written to out/ and read back.
internal fun Architecture.reportOn(repo: Repository, before: String = "HEAD~1", after: String = "HEAD"): Outputs {
    val out = repo.dir.resolve("out")
    process(
        DiffReport,
        DiffReport.Args(
            before = before,
            after = after,
            markdownOutputFile = out.resolve("diff-report.md").path,
            htmlOutputFile = out.resolve("diff-report.html").path,
            jsonOutputFile = out.resolve("diff-report.json").path,
            yamlOutputFile = out.resolve("diff-report.yaml").path,
        ),
        RealFileSystem(repo.dir),
    ).getOrThrow()
    return Outputs(
        out = out,
        summary = out.resolve("diff-report.md").readText(),
        markdown = allMarkdown(out),
        html = out.resolve("diff-report.html").readText(),
        json = JsonMapper().readValue(out.resolve("diff-report.json").readText(), Any::class.java),
        yaml = out.resolve("diff-report.yaml").readText(),
    )
}

private fun Any?.at(vararg path: Any): Any? = path.fold(this) { node, key ->
    when (key) {
        is String -> (node as? Map<*, *>)?.get(key)
        is Int -> (node as? List<*>)?.getOrNull(key)
        else -> null
    }
}

// The sections of the JSON report that list [path]: the qualified names of the roles, then the keys of the files no role owns.
internal fun sectionsOf(json: Any?, path: String): List<String> {
    fun lists(files: Any?) = (files as? List<*>).orEmpty().any { it.at("path") == path }
    fun roles(nodes: Any?): List<String> = (nodes as? List<*>).orEmpty().flatMap { node ->
        if (node.at("type") == "group") roles(node.at("children")) else listOfNotNull(node.at("qualifiedName")?.toString()?.takeIf { lists(node.at("files")) })
    }
    return roles(json.at("nodes")) + listOf("noRole", "baselined", "noRoleDeleted", "ignored").filter { lists(json.at(it, "files")) }
}

// The architecture test with -Dkatachi.baseline.update=true: the baseline records every violation of the tree as it is now.
internal fun Architecture.recordBaseline(repo: Repository) {
    assertWith(RealFileSystem(repo.dir), emptyList(), maxViolations = null, environment = baselineEnvironment(update = true))
}

// What the architecture test fails on for the tree as it is now, after the baseline held back what it records.
internal fun Architecture.failuresOfArchitectureTest(repo: Repository): List<String> = try {
    assertWith(RealFileSystem(repo.dir), emptyList(), maxViolations = null, environment = baselineEnvironment(update = false))
    emptyList()
} catch (failure: KatachiArchitectureAssertionError) {
    failure.violations.filter { it.severity == Severity.Error }.map { "[${it.label}] ${it.path}" }
}

// A run of its own each time: the runs of one JVM would otherwise refuse a second run that finds something else.
internal fun baselineEnvironment(update: Boolean): BaselineEnvironment = BaselineEnvironment(
    systemProperty = { if (update && it == "katachi.baseline.update") "true" else null },
    environmentVariable = { null },
    standardError = {},
    runs = BaselineRuns(),
)

internal class Repository(val dir: File) {
    fun write(path: String, content: String) {
        dir.resolve(path).apply { parentFile.mkdirs() }.writeText(content)
    }

    fun move(from: String, to: String) {
        dir.resolve(to).parentFile.mkdirs()
        git("mv", from, to)
    }

    fun commit(message: String) {
        git("add", "-A")
        git("-c", "user.name=t", "-c", "user.email=t@example.com", "commit", "-q", "--allow-empty", "-m", message)
    }

    fun git(vararg args: String): String {
        val process = ProcessBuilder(listOf("git", *args)).directory(dir).redirectErrorStream(true).start()
        val output = process.inputStream.readBytes().toString(Charsets.UTF_8)
        if (process.waitFor() != 0) throw IllegalStateException("git ${args.joinToString(" ")} failed: $output")
        return output
    }
}

// The way a reader runs a command copied from the report: pasted into a shell.
internal fun sh(dir: File, command: String): String {
    val process = ProcessBuilder("sh", "-c", command).directory(dir).redirectErrorStream(true).start()
    val output = process.inputStream.readBytes().toString(Charsets.UTF_8)
    if (process.waitFor() != 0) throw IllegalStateException("$command failed: $output")
    return output
}

// The Importance squares of the Markdown report, joined by U+2060 WORD JOINER so GitHub does not wrap them.
internal fun squares(square: String, count: Int): String = List(count) { square }.joinToString("\u2060")

internal inline fun withRepository(block: (Repository) -> Unit) {
    val dir = Files.createTempDirectory("katachi-diff").toFile()
    try {
        val repo = Repository(dir)
        repo.git("init", "-q")
        repo.write("gradlew", "")
        repo.write(".gitignore", "out/\n")
        block(repo)
    } finally {
        dir.deleteRecursively()
    }
}

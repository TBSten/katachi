package me.tbsten.katachi.intellij

import com.intellij.driver.client.Remote
import com.intellij.driver.sdk.waitFor
import com.intellij.ide.starter.runner.Starter
import com.intellij.ide.starter.di.di
import com.intellij.ide.starter.path.GlobalPaths
import org.kodein.di.DI
import org.kodein.di.bindSingleton
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.TimeUnit
import kotlin.io.path.name
import kotlin.io.path.readLines
import kotlin.io.path.readText
import kotlin.io.path.writeText

abstract class GenerationIdeErrorsTestBase {
    internal val sample: Path = Paths.get(System.getProperty("katachi.smoke.sampleProject"))

    internal val ideHome: Path = Paths.get(System.getProperty("katachi.smoke.ideHome"))

    internal val workDir: Path = Paths.get(System.getProperty("katachi.smoke.workDir")).resolve("ide-errors")

    /**
     * Gives the sample's Repository role a `.template { }` of its own -- of these three, the only
     * one with no template yet (Service and Controller already have one) -- so that one Generate
     * runs three builds in a row: `.template(id, title) { }` attaches to one of the role's own
     * `layout { }` file declarations (design draft section 1), so this swaps the role's one
     * unnamed-wildcard file declaration for the same file named with `capture("name")` and templated.
     */
    internal fun addTemplates(sampleJvm: Path) {
        val role = sampleJvm.resolve("architecture-test/src/test/kotlin/com/example/data/RepositoryRole.kt")
        val existing = "\"*Repository\".ktFile()"
        val source = role.readText()
        check(existing in source) { "$role no longer declares the Repository file the way this test expects" }
        val replacement = """
            |"${'$'}{capture("name")}Repository".ktFile().template {
            |                val name = captureValue("name")
            |                "package com.example.repository\n\nclass ${'$'}{name}Repository\n"
            |            }
        """.trimMargin()
        // `template` is an extension function, so the role needs its import to compile.
        val anchor = "import me.tbsten.katachi.dsl.kotlin.ktFile\n"
        check(anchor in source) { "$role no longer imports ktFile the way this test expects" }
        val withImport = if (TEMPLATE_IMPORT in source) source else source.replace(anchor, anchor + TEMPLATE_IMPORT)
        // `template` and `capture` are ExperimentalKatachiApi, so a role that does not opt in yet needs both lines.
        val withOptIn = if (OPT_IN in withImport) {
            withImport
        } else {
            OPT_IN + "\n\n" + withImport.replace(anchor, anchor + EXPERIMENTAL_IMPORT)
        }
        role.writeText(withOptIn.replace(existing, replacement))
    }

    /** The fields each template asks for: the Controller's package level is `capture("resource")` as well. */
    internal fun argsOf(template: String, round: Int): String = when (template) {
        CONTROLLER_TEMPLATE -> "name=ErrorProbe$round\nresource=probe$round"
        else -> "name=ErrorProbe$round"
    }

    internal companion object {
        const val TEMPLATE_IMPORT = "import me.tbsten.katachi.dsl.template\n"
        const val OPT_IN = "@file:OptIn(ExperimentalKatachiApi::class)"
        const val EXPERIMENTAL_IMPORT = "import me.tbsten.katachi.ExperimentalKatachiApi\n"
        const val SERVICE_TEMPLATE = "Domain.Service"
        const val REPOSITORY_TEMPLATE = "Data.Repository"
        const val CONTROLLER_TEMPLATE = "Api.Controller"
        val TEMPLATES = listOf(SERVICE_TEMPLATE, REPOSITORY_TEMPLATE, CONTROLLER_TEMPLATE)

        /** The error depends on how the EDT orders things, so the builds run back to back many times. */
        const val ROUNDS = 8

        /**
         * Errors the IDE logs that have nothing to do with katachi: the Performance Testing plugin
         * Starter installs fails on the headless graphics of the test IDE.
         */
        val UNRELATED_ERRORS = listOf("Unsupported graphics configuration")

        /** The lines the IDE logs after an error, describing the IDE rather than an error. */
        val ERROR_CONTEXT = listOf("SEVERE - #c.i.o.a.i.ExceptionsKt - ", "SEVERE - #c.i.i.p.PluginManager - ")
            .flatMap { logger -> listOf("IntelliJ IDEA", "Android Studio", "JDK:", "OS:", "Last Action:", "Plugin to blame:").map { logger + it } }
    }
}

/** [KatachiDebugBridgeRef] with "uncheck all", to generate more than once. */
@Remote("me.tbsten.katachi.intellij.ide.debug.KatachiDebugBridge", plugin = "me.tbsten.katachi.intellij")
interface GenerationBridgeRef {
    fun describeState(): String

    fun checkAndFill(template: String, args: String): Boolean

    fun generate()

    fun uncheckAll()
}

// TODO: the next four are copies of ToolWindowSmokeTest's private helpers; share them once that
//  file can be edited (a shared file needs the `*Test` naming of the IdePluginTest role relaxed).

/**
 * Starter puts its IDE copies, configs and logs under `<git root>/out/ide-tests` by default,
 * which here is the katachi repository itself; move them under [directory].
 */
internal fun keepStarterFilesUnder(directory: Path) {
    Files.createDirectories(directory)
    di = DI {
        extend(di)
        bindSingleton<GlobalPaths>(overrides = true) { object : GlobalPaths(directory) {} }
    }
}

/**
 * The IDE the build resolved is the `Contents` of a macOS bundle, and Starter only accepts a
 * `.app` directory, so the bundle is rebuilt around a copy of it under [workDir]. A copy and not a
 * symbolic link: macOS kills (exit 137) a signed launcher whose bundle is a link to elsewhere.
 */
internal fun appBundleOf(contents: Path, workDir: Path): Path {
    val bundle = workDir.resolve("ide/${SmokeProduct.appName}")
    if (!Files.exists(bundle.resolve("Contents/Info.plist"))) {
        runCommand(workDir, "rm", "-rf", bundle.toString())
        Files.createDirectories(bundle)
        runCommand(workDir, "ditto", contents.toString(), bundle.resolve("Contents").toString())
    }
    return bundle
}

/**
 * Copies the katachi repository that holds [sample] into [destination] without build output, so
 * that the IDE opens the copy (sample/jvm includes the whole repository). `git init` keeps
 * katachi's `gitTracked()` working in the copy. Returns [destination].
 */
internal fun copyOfRepository(sample: Path, workDir: Path): Path {
    val repository = sample.resolve("../..").normalize()
    // A fresh directory each run: Finder writes .DS_Store back into a copy while it is deleted, so `rm -rf` of a fixed path fails.
    Files.createDirectories(workDir)
    Files.newDirectoryStream(workDir, "repository*").use { entries -> entries.forEach { it.toFile().deleteRecursively() } }
    val destination = Files.createTempDirectory(workDir, "repository-")
    runCommand(workDir, "rsync", "-a", *REPOSITORY_COPY_EXCLUDES, "$repository/", "$destination/")
    runCommand(destination, "git", "init", "-q")
    return destination
}

internal fun runCommand(directory: Path, vararg command: String) {
    Files.createDirectories(directory)
    val process = ProcessBuilder(*command).directory(directory.toFile()).inheritIO().start()
    check(process.waitFor(5, TimeUnit.MINUTES) && process.exitValue() == 0) { "${command.joinToString(" ")} failed" }
}

/**
 * The errors the IDE logged under [testHome]: every `SEVERE` entry of each `idea.log` (the level
 * `Logger.error` writes, which the IDE also shows as a red error), with the lines that follow it up
 * to the next entry, so that the stack trace comes along.
 */
internal fun ideErrorsUnder(testHome: Path): List<String> {
    val logs = Files.walk(testHome).use { paths -> paths.filter { it.name == "idea.log" }.toList() }
    return logs.flatMap { log -> severeEntriesOf(log.readLines()) }
}

internal val LOG_ENTRY_START = Regex("""^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2},\d{3} """)

internal fun severeEntriesOf(lines: List<String>): List<String> {
    val entries = mutableListOf<String>()
    var current: StringBuilder? = null
    for (line in lines) {
        if (LOG_ENTRY_START.containsMatchIn(line)) {
            current?.let { entries += it.toString() }
            current = if (" SEVERE - " in line) StringBuilder(line) else null
        } else {
            current?.append('\n')?.append(line)
        }
    }
    current?.let { entries += it.toString() }
    return entries
}

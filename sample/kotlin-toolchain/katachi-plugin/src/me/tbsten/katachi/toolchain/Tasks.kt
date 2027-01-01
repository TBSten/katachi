package me.tbsten.katachi.toolchain

import org.jetbrains.amper.plugins.Classpath
import org.jetbrains.amper.plugins.ExecutionAvoidance
import org.jetbrains.amper.plugins.Input
import org.jetbrains.amper.plugins.Output
import org.jetbrains.amper.plugins.TaskAction
import java.io.File
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.createParentDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.div
import kotlin.io.path.writeText

/**
 * Writes `GeneratedKatachiEntryPoint.kt` into [outputDir], which `plugin.yaml` hands to the
 * module as generated Kotlin sources.
 *
 * ## Example
 * ```yaml
 * tasks:
 *   generateEntryPoint:
 *     action: !me.tbsten.katachi.toolchain.generateEntryPoint
 *       architecture: ${pluginSettings.architecture}
 *       processors: ${pluginSettings.processors}
 *       outputDir: ${taskOutputDir}
 * ```
 *
 * @throws KatachiToolchainSettingsException when a name in the settings cannot be written into
 *   Kotlin source.
 */
@OptIn(kotlin.io.path.ExperimentalPathApi::class)
@TaskAction
fun generateEntryPoint(
    architecture: String,
    processors: Map<String, String>,
    @Output outputDir: Path,
) {
    val source = renderEntryPoint(architecture, resolveProcessors(architecture, processors))
    outputDir.deleteRecursively()
    val file = outputDir / ENTRY_POINT_RELATIVE_PATH
    file.createParentDirectories()
    file.writeText(source)
}

/**
 * Runs katachi's `main()` on the module's runtime classpath, with the module's directory as the
 * working directory -- the same run the Gradle plugin's `katachi<Key>` tasks start.
 *
 * It never counts as up to date: a processor reads the project's files, which are not inputs
 * this task can name.
 *
 * ## Example
 * ```yaml
 * tasks:
 *   docs:
 *     action: !me.tbsten.katachi.toolchain.runProcessors
 *       keys: docs
 *       classpath: ${module.runtimeClasspath}
 *       moduleDir: ${module.rootDir}
 *       processors: ${pluginSettings.processors}
 *       args: ${pluginSettings.args}
 * ```
 *
 * @param keys the processors this command runs, separated by `,`. Blank reads them from
 *   `KATACHI_PROCESSORS`.
 * @param moduleDir a string, not a path: the classpath already holds files inside the
 *   directory, and the Kotlin Toolchain refuses an input nested in another.
 * @throws KatachiToolchainSettingsException when the settings or the environment name something
 *   that cannot run.
 * @throws KatachiProcessorFailedException when the JVM exits with a failure.
 */
@TaskAction(executionAvoidance = ExecutionAvoidance.Disabled)
fun runProcessors(
    @Input classpath: Classpath,
    moduleDir: String,
    keys: String,
    processors: Map<String, String>,
    args: Map<String, Map<String, String>>,
) {
    val run = planProcessorRun(
        commandKeys = keys,
        // The architecture was checked when the entry point was generated; only the keys matter here.
        processors = builtInProcessors + processors,
        configuredArgs = args,
        environment = System.getenv(),
    )
    val java = Path(System.getProperty("java.home")) / "bin" / "java"
    val command = buildList {
        add(java.toString())
        addAll(run.jvmArguments)
        add("-cp")
        add(classpath.resolvedFiles.joinToString(File.pathSeparator))
        add("me.tbsten.katachi.processor.internal.MainKt")
        addAll(run.programArguments)
    }
    val exitCode = ProcessBuilder(command)
        .directory(File(moduleDir))
        .inheritIO()
        .start()
        .waitFor()
    if (exitCode != 0) throw KatachiProcessorFailedException(run.keys, exitCode)
}

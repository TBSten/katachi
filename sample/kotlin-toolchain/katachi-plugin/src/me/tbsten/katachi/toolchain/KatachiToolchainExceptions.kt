package me.tbsten.katachi.toolchain

/**
 * Thrown when what a module wrote under `plugins: katachi:`, or what a run was given through
 * the environment, cannot be turned into a katachi run.
 *
 * ## Example
 * ```kt
 * try {
 *     resolveProcessors(architecture = "projectArchitecture", registered = emptyMap())
 * } catch (e: KatachiToolchainSettingsException) {
 *     e.problems.forEach(::println)
 * }
 * ```
 *
 * @property problems one line per value that has to be fixed.
 */
class KatachiToolchainSettingsException internal constructor(
    val problems: List<String>,
) : IllegalArgumentException(
    buildString {
        appendLine("The katachi plugin cannot run with these settings.")
        for (problem in problems) appendLine("  - $problem")
        append("Fix them under `plugins: katachi:` in the module.yaml of the module that enables the plugin, or in the environment of this run.")
    },
)

/**
 * Thrown when the JVM that ran the processors exited with a failure. What went wrong was
 * printed by that JVM, above this exception.
 *
 * ## Example
 * ```kt
 * try {
 *     runProcessors(classpath, moduleDir, keys = "docs", processors = emptyMap(), args = emptyMap())
 * } catch (e: KatachiProcessorFailedException) {
 *     println("katachi ${e.keys} exited with ${e.exitCode}")
 * }
 * ```
 *
 * @property keys the processors the run selected.
 * @property exitCode the exit code of the JVM.
 */
class KatachiProcessorFailedException internal constructor(
    val keys: List<String>,
    val exitCode: Int,
) : IllegalStateException(
    "katachi ${keys.joinToString(",")} failed with exit code $exitCode. " +
        "The cause is in the output above this line.",
)

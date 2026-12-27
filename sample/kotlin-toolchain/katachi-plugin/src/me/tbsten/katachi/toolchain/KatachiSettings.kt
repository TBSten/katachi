package me.tbsten.katachi.toolchain

import org.jetbrains.amper.plugins.Configurable

/**
 * What a module writes under `plugins: katachi:` in its `module.yaml`. The counterpart of the
 * Gradle plugin's `katachi { }` block.
 *
 * ## Example
 * ```yaml
 * plugins:
 *   katachi:
 *     enabled: true
 *     architecture: com.example.architecture.projectArchitecture
 *     processors:
 *       layout: me.tbsten.katachi.check.LayoutCheck
 *     args:
 *       docs:
 *         outputDir: ../docs
 * ```
 */
@Configurable
interface KatachiSettings {
    /**
     * The fully qualified name of the top level `val` holding the `Architecture`, such as
     * `com.example.architecture.projectArchitecture`. It has to live in the module's `src`.
     */
    val architecture: String

    /**
     * Processors of the project's own, key to fully qualified class name. They join the built-in
     * ones (`docs`, `diff`, `template`, `templates`, `resolveRole`) and run with
     * `KATACHI_PROCESSORS=<key> ./kotlin do katachiProcessors`.
     */
    val processors: Map<String, String> get() = emptyMap()

    /** Arguments given to a processor on every run, processor key to `name: value`. */
    val args: Map<String, Map<String, String>> get() = emptyMap()
}

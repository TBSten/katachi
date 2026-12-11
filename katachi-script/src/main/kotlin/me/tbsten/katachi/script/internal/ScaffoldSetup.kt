package me.tbsten.katachi.script.internal

import java.nio.file.Path

/** Everything `scaffold` decided before it prints the plan and writes the files. */
internal class ScaffoldSetup(
    val pkg: String,
    val root: Path,
    val settings: GradleFile,
    val rootBuild: GradleFile,
    val module: ModuleDir,
    /** The directory of ProjectArchitecture.kt and its test, relative to [root]. */
    val srcDir: String,
    val toolchain: Toolchain,
    val katachi: KatachiVersionChoice,
    val kotlin: KotlinChoice,
    val mavenLocal: Boolean,
    val konsist: Boolean,
    val testFramework: TestFrameworkChoice,
    val deps: DependencyChoice,
    val placement: KotlinPlacement,
    /** The Kotlin plugin line of the module's `plugins { }`. */
    val kotlinPlugin: String,
    val kotestVersion: String,
    val settingsNeedsInclude: Boolean,
    /** The repositories `pluginManagement { }` lacks; empty when nothing is added. */
    val pluginReposMissing: List<String>,
    /** Whether git already ignores the module's build directory. */
    val buildDirIgnored: Boolean,
) {
    val rootNeedsPlugin: Boolean get() = placement == KotlinPlacement.ADD
    val settingsNeedsPluginRepos: Boolean get() = pluginReposMissing.isNotEmpty()
    val missingReposText: String get() = pluginReposMissing.joinToString(" ")
}

package me.tbsten.katachi.dsl.toolchain

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.GroupScope
import me.tbsten.katachi.dsl.KatachiDuplicateDeclarationException
import me.tbsten.katachi.dsl.LayoutFile
import me.tbsten.katachi.dsl.LayoutScope
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

/**
 * Declares the files every Kotlin Toolchain project has, as a `"KotlinToolchain"` group with
 * one role per kind of file, kept out of the generated documentation.
 *
 * The Kotlin Toolchain is JetBrains' `kotlin` command, which builds a project from YAML files
 * instead of Gradle build scripts. This is what `gradle { }` is to a Gradle build.
 *
 * | role | files |
 * |---|---|
 * | `KotlinToolchain.Wrapper` | `kotlin`, `kotlin.bat` |
 * | `KotlinToolchain.ProjectFile` | `project.yaml` |
 * | `KotlinToolchain.ModuleFile` | `module.yaml` of every module, at any depth |
 * | `KotlinToolchain.ModuleTemplate` | `*.module-template.yaml`, at any depth |
 * | `KotlinToolchain.PluginFile` | `plugin.yaml` of every local plugin, at any depth |
 * | `KotlinToolchain.VersionCatalog` | `libs.versions.toml`, at the root or inside `gradle` |
 *
 * Only the two wrapper scripts are required. Pass `requireWrapper = false` for a project that
 * runs a globally installed `kotlin`. `project.yaml` is not required either, because a project
 * of one module does not have one.
 *
 * What a module holds besides `module.yaml` (`src`, `test`, `resources`) is left to the
 * project's own roles.
 *
 * ## Example 1: Declare the Kotlin Toolchain files
 * ```kt
 * import me.tbsten.katachi.dsl.architecture
 * import me.tbsten.katachi.dsl.toolchain.kotlinToolchain
 *
 * val arch = architecture {
 *     kotlinToolchain()
 *     "Service".role { layout { "app/src/service" / "*Service.kt".file() } }
 * }
 * ```
 *
 * ## Example 2: A project without the wrapper, plus a file of its own
 * ```kt
 * import me.tbsten.katachi.dsl.architecture
 * import me.tbsten.katachi.dsl.toolchain.kotlinToolchain
 *
 * val arch = architecture {
 *     kotlinToolchain(requireWrapper = false) {
 *         "Formatter".role {
 *             documented = false
 *             layout { ".editorconfig".file() }
 *         }
 *     }
 * }
 * ```
 *
 * @param requireWrapper whether a missing wrapper script is reported. `false` still allows the
 *   scripts; it only stops asking for them.
 * @param block written inside the `"KotlinToolchain"` group, for roles and groups of the
 *   project's own. They come after katachi's roles.
 * @throws KatachiDuplicateDeclarationException when [block] declares a role named like one of katachi's.
 */
@ExperimentalKatachiApi
public fun DeclarationContainerScope.kotlinToolchain(
    requireWrapper: Boolean = true,
    block: GroupScope.() -> Unit = {},
): Unit = "KotlinToolchain".group {
    title = "Kotlin Toolchain"
    summary = "The files that make this project a Kotlin Toolchain project"
    documented = false

    toolchainRole("Wrapper", "The scripts that download and run the pinned Kotlin Toolchain, for Unix and Windows") {
        "kotlin".file().optionalUnless(requireWrapper)
        "kotlin.bat".file().optionalUnless(requireWrapper)
    }
    toolchainRole("ProjectFile", "Which modules and local plugins make up the project") {
        "project.yaml".file().optional()
    }
    toolchainRole("ModuleFile", "How one module is built, one per module") {
        atAnyDepth("module.yaml")
    }
    toolchainRole("ModuleTemplate", "Settings shared by the modules that apply the template") {
        atAnyDepth("*.module-template.yaml")
    }
    toolchainRole("PluginFile", "The tasks and commands a local plugin adds") {
        atAnyDepth("plugin.yaml")
    }
    toolchainRole("VersionCatalog", "The versions of the project's dependencies") {
        "libs.versions.toml".file().optional()
        "gradle/libs.versions.toml".file().optional()
    }

    block()
}

private fun GroupScope.toolchainRole(name: String, summary: String, layout: LayoutScope.() -> Unit) {
    name.role {
        this.summary = summary
        documented = false
        layout(layout)
    }
}

// `**` stands for one directory or more, so the project root is written on its own line.
private fun LayoutScope.atAnyDepth(fileName: String) {
    fileName.file().optional()
    ("**" / fileName.file()).optional()
}

private fun LayoutFile.optionalUnless(required: Boolean): LayoutFile = if (required) this else optional()

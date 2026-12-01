package me.tbsten.katachi.script.internal

import java.nio.file.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

private val RUNTIME_CONFIGURATIONS = setOf("implementation", "api", "runtimeOnly")

/**
 * What each `implementation` / `api` / `runtimeOnly` in [lines] declares: the text inside its parentheses, read across
 * lines (`implementation(` with the coordinates on the next line), or the rest of the line for Groovy's
 * `implementation "..."`. Comments and strings are skipped when looking for the configuration names.
 */
internal fun runtimeDependencyDeclarations(lines: List<String>): List<String> {
    val text = lines.map(::stripLineComment).joinToString("\n")
    val found = mutableListOf<String>()
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            c == '"' || c == '\'' -> i = skipString(text, i)
            text.startsWith("/*", i) -> i = text.indexOf("*/", i + 2).let { if (it < 0) text.length else it + 2 }
            c.isLetter() || c == '_' -> {
                val start = i
                while (i < text.length && (text[i].isLetterOrDigit() || text[i] == '_')) i++
                if ((start == 0 || text[start - 1] != '.') && text.substring(start, i) in RUNTIME_CONFIGURATIONS) {
                    var at = i
                    while (at < text.length && (text[at] == ' ' || text[at] == '\t')) at++
                    found += if (at < text.length && text[at] == '(') {
                        text.substring(at + 1, closingParenthesis(text, at))
                    } else {
                        text.substring(at, text.indexOf('\n', at).let { if (it < 0) text.length else it })
                    }
                }
            }
            else -> i++
        }
    }
    return found
}

/** Whether a subproject (not in another build) requests a Kotlin plugin with a version. The kit's `kotlin_plugin_requested_by_subprojects`. */
internal fun kotlinPluginRequestedBySubprojects(root: Path, moduleDir: String): Boolean {
    var pattern = "kotlin\\(\"($KOTLIN_KGP_IDS)\"\\)\\s+version|id[\\s(]+[\"']org\\.jetbrains\\.kotlin\\.($KOTLIN_KGP_IDS)[\"']\\)?\\s+version"
    val accessors = catalogKotlinAccessorsJoined(root, "plugins")
    if (accessors.isNotEmpty()) pattern += "|alias\\(($accessors)"
    val regex = Regex(pattern)
    for (file in findBuildFiles(root, moduleDir, extraPruned = setOf("buildSrc"))) {
        var dir = file.substringBeforeLast('/', "")
        if (dir.isEmpty()) continue
        var otherBuild = false
        while (dir.isNotEmpty()) {
            if (root.resolve(dir).resolve("settings.gradle.kts").isRegularFile() || root.resolve(dir).resolve("settings.gradle").isRegularFile()) {
                otherBuild = true
                break
            }
            dir = dir.substringBeforeLast('/', "")
        }
        if (otherBuild) continue
        if (root.resolve(file).linesOrEmpty().naiveStripped().any { regex.containsMatchIn(it) }) return true
    }
    return false
}

internal enum class KotlinPlacement(val cliName: String) { ROOT("root"), ADD("add"), MODULE("module") }

/** How :architecture-test's kotlin("jvm") resolves. The kit's `kotlin_plugin_placement`. */
internal fun kotlinPluginPlacement(root: Path, rootBuild: Path, moduleDir: String): KotlinPlacement = when {
    kotlinPluginDeclaredIn(root, rootBuild) || kotlinPluginInBuildSrc(root, rootBuild) -> KotlinPlacement.ROOT
    kotlinPluginRequestedBySubprojects(root, moduleDir) -> KotlinPlacement.MODULE
    else -> KotlinPlacement.ADD
}

// ---------------------------------------------------------------- editing the root build file

/**
 * Declares the Kotlin JVM plugin with apply false in the root build file. Returns the line to add by
 * hand when the file has a top-level buildscript { } and no plugins { } (null when written). The
 * kit's `add_root_plugin`.
 */
internal fun ScriptContext.addRootPlugin(root: Path, rootBuild: GradleFile, kotlin: String): String? {
    val line = if (rootBuild.dsl == Dsl.GROOVY) {
        "    id 'org.jetbrains.kotlin.jvm' version '$kotlin' apply false"
    } else {
        "    id(\"org.jetbrains.kotlin.jvm\") version \"$kotlin\" apply false"
    }
    val file = root.resolve(rootBuild.name)
    if (!file.isRegularFile()) {
        file.writeEditLines(listOf("plugins {", line, "}"))
        return null
    }
    val lines = file.editLines()
    val pluginsStart = Regex("^plugins\\s*\\{")
    if (lines.any { pluginsStart.containsMatchIn(it) }) {
        editWithBackup(file) { current ->
            val at = current.indexOfFirst { pluginsStart.containsMatchIn(it) }
            current.take(at + 1) + line + current.drop(at + 1)
        }
        return null
    }
    if (lines.any { Regex("^buildscript\\s*\\{").containsMatchIn(it) }) return line
    editWithBackup(file) { current ->
        val out = mutableListOf<String>()
        var placed = false
        var seenImport = false
        for (l in current) {
            if (!placed && Regex("^import\\s").containsMatchIn(l)) {
                out += l
                seenImport = true
                continue
            }
            if (!placed && seenImport && l.isBlank()) {
                out += l
                continue
            }
            if (!placed) {
                out += listOf("plugins {", line, "}", "")
                placed = true
            }
            out += l
        }
        if (!placed) out += listOf("plugins {", line, "}")
        out
    }
    return null
}

private fun Path.linesOrEmpty(): List<String> = if (isRegularFile()) runCatching { editLines() }.getOrDefault(emptyList()) else emptyList()

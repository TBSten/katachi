package me.tbsten.katachi.script.internal

import java.nio.file.Path
import kotlin.io.path.name

/**
 * Adds [wanted] to pluginManagement { repositories { } }. Returns what to add by hand when the block
 * is on one line (null when written). The kit's `add_plugin_repositories`.
 */
internal fun ScriptContext.addPluginRepositories(root: Path, settings: GradleFile, wanted: List<String>): String? {
    val file = root.resolve(settings.name)
    val info = settingsBlockInfo(file.editLines(), "pluginManagement")
    val hasLocal = wanted.any { it.startsWith("mavenLocal") }
    val hasCentral = wanted.any { it.startsWith("mavenCentral") }
    if (info.oneLine) return wanted.joinToString(" ")
    editWithBackup(file) { lines ->
        val out = mutableListOf<String>()
        if (info.start == 0 || info.repo == 0) {
            val lastImport = lines.indexOfLast { Regex("^import\\s").containsMatchIn(it) } + 1
            fun repos() = buildList {
                add("    repositories {")
                if (hasLocal) add("        mavenLocal()")
                add("        gradlePluginPortal()")
                add("        mavenCentral()")
                add("    }")
            }
            fun block() = listOf("pluginManagement {") + repos() + listOf("}", "")
            if (info.start == 0 && lastImport == 0) out += block()
            for ((index, line) in lines.withIndex()) {
                val nr = index + 1
                out += line
                if (info.start == 0 && lastImport > 0 && nr == lastImport) {
                    out += ""
                    out += block()
                }
                if (info.start > 0 && nr == info.start) out += repos()
            }
        } else {
            val indent = lines[info.repo - 1].takeWhile { it.isWhitespace() } + "    "
            for ((index, line) in lines.withIndex()) {
                val nr = index + 1
                if (nr == info.repoEnd && hasCentral) out += "${indent}mavenCentral()"
                out += line
                if (nr == info.repo && hasLocal) out += "${indent}mavenLocal()"
            }
        }
        out
    }
    return null
}

internal enum class DependencyMavenLocal { ADDED, PRESENT, MANUAL }

/** For developers (KATACHI_MAVEN_LOCAL): mavenLocal() for dependencies too. The kit's `add_dependency_maven_local`. */
internal fun addDependencyMavenLocal(root: Path, settings: GradleFile): DependencyMavenLocal {
    val file = root.resolve(settings.name)
    val lines = file.editLines()
    val info = settingsBlockInfo(lines, "dependencyResolutionManagement")
    if (info.start == 0 || info.repo == 0 || info.oneLine) return DependencyMavenLocal.MANUAL
    if (rangeHas(lines, info.repo, info.repoEnd, "mavenLocal()")) return DependencyMavenLocal.PRESENT
    val indent = lines[info.repo - 1].takeWhile { it.isWhitespace() } + "    "
    file.writeEditLines(lines.take(info.repo) + "${indent}mavenLocal()" + lines.drop(info.repo))
    return DependencyMavenLocal.ADDED
}

private fun rangeHas(lines: List<String>, from: Int, to: Int, text: String): Boolean =
    lines.subList((from - 1).coerceAtLeast(0), to.coerceAtMost(lines.size)).naiveStripped().any { it.contains(text) }

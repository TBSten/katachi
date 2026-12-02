package me.tbsten.katachi.script.internal

import java.nio.file.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * Writes [plan]'s additions at the end of each table (before its trailing blank lines), creating
 * missing tables at the end of the file. The kit's `write_catalog_entries`.
 */
internal fun ScriptContext.writeCatalogEntries(root: Path, plan: CatalogPlan) {
    if (!plan.added) return
    val pending = mapOf("versions" to plan.versions, "libraries" to plan.libraries, "plugins" to plan.plugins)
    editWithBackup(root.resolve(CATALOG_FILE)) { lines ->
        val out = mutableListOf<String>()
        val done = mutableSetOf<String>()
        val blanks = mutableListOf<String>()
        var section = ""
        fun flush() {
            val adding = pending[section].orEmpty()
            if (section.isNotEmpty() && adding.isNotEmpty() && section !in done) {
                out += adding
                done += section
            }
            out += blanks
            blanks.clear()
        }
        for (line in lines) {
            when {
                Regex("^\\s*\\[").containsMatchIn(line) -> {
                    flush()
                    section = line.replace(Regex("[\\[\\]\\s]"), "")
                    out += line
                }

                line.isBlank() -> blanks += line

                else -> {
                    out += blanks
                    blanks.clear()
                    out += line
                }
            }
        }
        flush()
        for ((name, adding) in pending) {
            if (adding.isNotEmpty() && name !in done) {
                out += ""
                out += "[$name]"
                out += adding
            }
        }
        out
    }
}

// ---------------------------------------------------------------- test framework

/** junit5 or kotest, with the file that said kotest. [OtherBuilds] are not read. The kit's `detect_test_framework`. */
internal fun detectTestFramework(root: Path, moduleDir: String): Pair<String, String?> {
    if (catalogEntries(root, "libraries").any { it.content.startsWith("io.kotest:") }) return "kotest" to CATALOG_FILE
    val hit = findBuildFiles(root, moduleDir, otherBuilds = OtherBuilds(root)).sortedBy { "./$it" }
        .filter { it.contains('/') }
        .firstOrNull { file -> root.resolve(file).linesOrEmpty().naiveStripped().any { it.contains("io.kotest") } }
    return if (hit != null) "kotest" to hit else "junit5" to null
}

/** The Kotest version to write as a literal. The kit's `kotest_version_literal`. */
internal fun kotestVersionLiteral(root: Path): String {
    val ref = catalogVersionRefForGroup(root, "io.kotest")
    if (ref.isEmpty()) return KOTEST_VERSION
    return catalogEntries(root, "versions").firstOrNull { it.alias == ref }?.content ?: KOTEST_VERSION
}

// ---------------------------------------------------------------- where kotlin("jvm") comes from

/** Whether [file]'s plugins { } / buildscript { } put the Kotlin Gradle plugin on the classpath. The kit's `kotlin_plugin_declared_in`. */
internal fun kotlinPluginDeclaredIn(root: Path, file: Path): Boolean {
    if (!file.isRegularFile()) return false
    var pattern = "org\\.jetbrains\\.kotlin\\.($KOTLIN_KGP_IDS)([\"']|$)|kotlin\\(\"($KOTLIN_KGP_IDS)\"\\)|kotlin-gradle-plugin|libs\\.plugins\\.kotlin[.]?([jJ]vm|[mM]ultiplatform|[aA]ndroid)([^A-Za-z0-9_.]|$)"
    val accessors = catalogKotlinAccessorsJoined(root, "plugins", "libraries")
    if (accessors.isNotEmpty()) pattern += "|$accessors"
    val regex = Regex(pattern)
    return rootPluginBlocks(file).any { regex.containsMatchIn(it) }
}

/** Whether the root build file applies a version-less dotted id (a convention plugin). The kit's `root_applies_convention_plugin`. */
internal fun rootAppliesConventionPlugin(file: Path): Boolean {
    if (!file.isRegularFile()) return false
    return rootPluginBlocks(file)
        .filter { Regex("id[\\s(]+[\"'][^\"']*\\.[^\"']*[\"']").containsMatchIn(it) }
        .filter { !Regex("version\\s+").containsMatchIn(it) }
        .any { !Regex("[\"'](org\\.jetbrains\\.kotlin|com\\.android)\\.").containsMatchIn(it) }
}

/**
 * Whether buildSrc or an applied included build depends on the Kotlin Gradle plugin, `embeddedKotlin("gradle-plugin")`
 * (Gradle's kotlin-dsl) included. The kit's `kotlin_plugin_in_buildsrc`.
 */
internal fun kotlinPluginInBuildSrc(root: Path, rootBuild: Path): Boolean {
    var pattern = "kotlin-gradle-plugin|kotlin\\(\"gradle-plugin\"|embeddedKotlin\\(\"gradle-plugin\""
    val accessors = catalogKotlinAccessorsJoined(root, "libraries")
    if (accessors.isNotEmpty()) pattern += "|$accessors"
    val regex = Regex(pattern)
    fun hasIt(dir: String) = listOf("build.gradle.kts", "build.gradle").map { root.resolve(dir).resolve(it) }.any { f ->
        runtimeDependencyDeclarations(f.linesOrEmpty()).any { regex.containsMatchIn(it) }
    }
    if (hasIt("buildSrc")) return true
    if (!rootAppliesConventionPlugin(rootBuild)) return false
    return includedBuildDirs(root).any(::hasIt)
}

/** Whether buildSrc or an included build uses the Kotlin that comes with Gradle, whose version no file of the project names. */
internal fun buildSrcUsesEmbeddedKotlin(root: Path): Boolean {
    val embedded = Regex("\\bembeddedKotlin(Version)?\\b")
    return (listOf("buildSrc") + includedBuildDirs(root)).any { dir ->
        listOf("build.gradle.kts", "build.gradle").any { name -> root.resolve(dir).resolve(name).linesOrEmpty().map(::stripLineComment).any { embedded.containsMatchIn(it) } }
    }
}

private fun Path.linesOrEmpty(): List<String> = if (isRegularFile()) runCatching { editLines() }.getOrDefault(emptyList()) else emptyList()

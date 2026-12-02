package me.tbsten.katachi.script.internal

import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import kotlin.io.path.deleteIfExists
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText

// Reading and editing the user's Gradle files (settings, the root build file, the version catalog).
// Ported from the install kit's sh, function by function. **These are the user's files**: when one
// is not shaped as expected, nothing is rewritten and the line to add is handed back instead.

/** The ids of the plugins inside kotlin-gradle-plugin; any of them puts kotlin("jvm") on the classpath too. */
internal const val KOTLIN_KGP_IDS: String = "jvm|multiplatform|android|js|kapt"

internal const val KATACHI_PLUGIN_ID: String = "me.tbsten.katachi"

internal const val JUNIT_VERSION: String = "5.14.4"

internal const val KOTEST_VERSION: String = "6.2.5"

// ---------------------------------------------------------------- lines

/** The lines of [this] as awk sees them: a final newline does not make an empty last line. */
internal fun Path.editLines(): List<String> {
    val text = readText()
    if (text.isEmpty()) return emptyList()
    val lines = text.split("\n")
    return if (text.endsWith("\n")) lines.dropLast(1) else lines
}

/** Writes [lines] through a temporary file, every line ending in a newline, as awk prints them. */
internal fun Path.writeEditLines(lines: List<String>) {
    val tmp = resolveSibling("$name.katachi.${ProcessHandle.current().pid()}")
    tmp.writeText(if (lines.isEmpty()) "" else lines.joinToString("\n", postfix = "\n"))
    Files.move(tmp, this, StandardCopyOption.REPLACE_EXISTING)
}

/** Rewrites [file] with [edit], keeping a .bak until it is written and restoring it on failure. */
internal fun ScriptContext.editWithBackup(file: Path, edit: (List<String>) -> List<String>) {
    val bak = file.resolveSibling("${file.name}.bak")
    Files.copy(file, bak, StandardCopyOption.REPLACE_EXISTING)
    try {
        file.writeEditLines(edit(file.editLines()))
        bak.deleteIfExists()
    } catch (e: IOException) {
        Files.move(bak, file, StandardCopyOption.REPLACE_EXISTING)
        die(Messages.GradleFiles.failedEditRestored(fileUri(file), e.message))
    }
}

// ---------------------------------------------------------------- finding build files

/**
 * Build files under [root] up to [maxDepth] levels, as `find -maxdepth` sees them (relative,
 * without `./`). Directories named build / node_modules, hidden ones, [skipModule], [extraPruned]
 * and [otherBuilds] are not entered.
 */
internal fun findBuildFiles(
    root: Path,
    skipModule: String?,
    extraPruned: Set<String> = emptySet(),
    maxDepth: Int = 6,
    otherBuilds: OtherBuilds? = null,
): List<String> {
    val skip = skipModule?.let { root.resolve(it).normalize() }
    val found = mutableListOf<String>()
    Files.walkFileTree(
        root,
        emptySet(),
        maxDepth,
        object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (dir == root) return FileVisitResult.CONTINUE
                val name = dir.name
                if (name == "build" || name == "node_modules" || name.startsWith(".") || name in extraPruned || dir.normalize() == skip) return FileVisitResult.SKIP_SUBTREE
                if (otherBuilds != null && dir in otherBuilds) return FileVisitResult.SKIP_SUBTREE
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (file.name == "build.gradle.kts" || file.name == "build.gradle") found.add(root.relativize(file).toString().replace('\\', '/'))
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
        },
    )
    return found
}

// ---------------------------------------------------------------- included builds

private val INCLUDE_BUILD = Regex("includeBuild\\s*\\(?\\s*[\"'][^\"']+[\"']")

private val INCLUDE_BUILD_HEAD = Regex("^includeBuild\\s*\\(?\\s*[\"']")

/**
 * The directories settings pulls in with includeBuild (build-logic and the like), relative, without
 * `.` and anything outside the repository. buildSrc is not one. The kit's `included_build_dirs`; lint
 * has the same extraction.
 */
internal fun includedBuildDirs(root: Path): List<String> {
    val settings = rootSettingsFile(root) ?: return emptyList()
    return settings.linesOrEmpty().naiveStripped()
        .flatMap { line -> INCLUDE_BUILD.findAll(line).map { it.value }.toList() }
        .map {
            it.replaceFirst(INCLUDE_BUILD_HEAD, "").replace(Regex("[\"']$"), "")
                .replace('\\', '/').removePrefix("./").removeSuffix("/")
        }
        .filter { it.isNotEmpty() && it != "." && !it.startsWith("..") }
}

private fun rootSettingsFile(root: Path): Path? = listOf("settings.gradle.kts", "settings.gradle").map(root::resolve).firstOrNull { it.isRegularFile() }

private val INCLUDE_CALL = Regex("(?<![A-Za-z0-9_.$])include(?![A-Za-z0-9_])")

private val QUOTED = Regex("\"([^\"\\\\]*)\"|'([^'\\\\]*)'")

/** `project(":app").projectDir = file("sample")` (Kotlin) and `project(':app').projectDir = new File(rootDir, 'sample')` / `file('sample')` (Groovy). */
private val PROJECT_DIR_ASSIGNMENT = Regex(
    "project\\(\\s*[\"'][^\"']+[\"']\\s*\\)\\s*\\.\\s*projectDir\\s*=\\s*(?:new\\s+)?(?:file|File)\\(\\s*(?:rootDir\\s*,\\s*)?[\"']([^\"'\\\\]+)[\"']\\s*\\)",
)

private val PROJECT_PATH = Regex("^:?[A-Za-z0-9_.-]+(:[A-Za-z0-9_.-]+)*$")

/**
 * The directories of the projects settings includes, relative (`include(":a:b")` and Groovy's `include ':a:b'` are `a/b`), read
 * from the string literals of each include, and the directory a `project(":a").projectDir = file("dir")` points a project at.
 * A directory set some other way is not followed.
 */
internal fun includedProjectDirs(root: Path): List<String> {
    val settings = rootSettingsFile(root) ?: return emptyList()
    val text = settings.linesOrEmpty().map(::stripLineComment).joinToString("\n")
    val dirs = mutableListOf<String>()
    for (call in INCLUDE_CALL.findAll(text)) {
        var at = call.range.last + 1
        while (at < text.length && (text[at] == ' ' || text[at] == '\t')) at++
        val arguments = if (at < text.length && text[at] == '(') text.substring(at + 1, closingParenthesis(text, at)) else restOfStatement(text, at)
        QUOTED.findAll(arguments)
            .map { it.groupValues[1].ifEmpty { it.groupValues[2] } }
            .filter { PROJECT_PATH.matches(it) }
            .forEach { dirs += it.removePrefix(":").replace(':', '/') }
    }
    PROJECT_DIR_ASSIGNMENT.findAll(text).forEach { dirs += it.groupValues[1].trim('/') }
    return dirs
}

/** From [start] to the end of its line, and on over the next lines while one ends in a comma (Groovy's `include ':a',`). */
private fun restOfStatement(text: String, start: Int): String {
    var end = start
    do {
        val lineEnd = text.indexOf('\n', end).let { if (it < 0) text.length else it }
        val continued = lineEnd < text.length && text.substring(end, lineEnd).trimEnd().endsWith(",")
        end = if (continued) lineEnd + 1 else lineEnd
    } while (continued)
    return text.substring(start, end)
}

private fun Path.linesOrEmpty(): List<String> = if (isRegularFile()) runCatching { editLines() }.getOrDefault(emptyList()) else emptyList()

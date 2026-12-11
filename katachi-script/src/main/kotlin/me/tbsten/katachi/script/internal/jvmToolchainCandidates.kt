package me.tbsten.katachi.script.internal

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.readText

private val TOOLCHAIN_PRUNED = setOf("build", ".gradle", ".git", ".kotlin", ".idea", ".local", "node_modules")

/**
 * Every JDK toolchain setting in the build: `jvmToolchain(N)` and `JavaLanguageVersion.of(N)`,
 * N written as a number, a catalog accessor or a `val` in the same file. Each as (N or null, file).
 * [OtherBuilds] are not read. The kit's `jvm_toolchain_candidates`.
 */
internal fun jvmToolchainCandidates(root: Path, moduleDir: String): List<Pair<Int?, String>> {
    val skip = root.resolve(moduleDir).normalize()
    val otherBuilds = OtherBuilds(root)
    val files = mutableListOf<Path>()
    Files.walkFileTree(
        root,
        object : java.nio.file.SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                if (dir != root && (dir.normalize() == skip || dir.name in TOOLCHAIN_PRUNED || dir in otherBuilds)) return java.nio.file.FileVisitResult.SKIP_SUBTREE
                return java.nio.file.FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                if (!attrs.isRegularFile) return java.nio.file.FileVisitResult.CONTINUE
                val name = file.name
                val relative = "./" + root.relativize(file).toString()
                val inBuildLogic = listOf("/buildSrc/", "/build-logic/", "/buildLogic/").any { relative.contains(it) }
                if (name.endsWith(".gradle.kts") || name.endsWith(".gradle") || (name.endsWith(".kt") && inBuildLogic)) files.add(file)
                return java.nio.file.FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, exc: IOException): java.nio.file.FileVisitResult = java.nio.file.FileVisitResult.CONTINUE
        },
    )
    val number = listOf(
        Regex(".*jvmToolchain\\s*\\(\\s*\"?([0-9]+)\"?\\s*\\).*"),
        Regex(".*JavaLanguageVersion\\.of\\(\\s*\"?([0-9]+)\"?\\s*\\).*"),
    )
    val identifier = listOf(
        Regex(".*jvmToolchain\\s*\\(\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*\\).*"),
        Regex(".*JavaLanguageVersion\\.of\\(\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*\\).*"),
    )
    val accessor = Regex(".*libs\\.versions\\.([A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*).*")
    val accessorTail = Regex("(\\.(get|toInt|toString|asProvider|orNull|getOrNull))+$")
    val result = mutableListOf<Pair<Int?, String>>()
    for (file in files.sortedBy { "./" + root.relativize(it).toString() }) {
        val lines = readLinesLenient(file).map(::stripLineComment)
        for (line in lines) {
            if (!line.contains("jvmToolchain") && !line.contains(Regex("JavaLanguageVersion\\.of"))) continue
            var n: String? = number.firstNotNullOfOrNull { it.matchEntire(line)?.groupValues?.get(1) }
            if (n == null) {
                val alias = accessor.matchEntire(line)?.groupValues?.get(1)?.replace(accessorTail, "")
                if (!alias.isNullOrEmpty()) n = catalogVersionNumber(root, alias)
            }
            if (n == null) {
                val id = identifier.firstNotNullOfOrNull { it.matchEntire(line)?.groupValues?.get(1) }
                if (id != null) {
                    val declaration = Regex(".*(const\\s+)?val\\s+${Regex.escape(id)}(\\s*:\\s*Int)?\\s*=\\s*\"?([0-9]+)\"?.*")
                    n = lines.firstNotNullOfOrNull { declaration.matchEntire(it)?.groupValues?.get(3) }
                }
            }
            result += n?.toIntOrNull() to root.relativize(file).toString()
        }
    }
    return result
}

internal class Toolchain(val n: Int?, val source: Msg)

/** The N for `jvmToolchain(N)`: the largest one the project already uses, never below 17. The kit's `detect_jvm_toolchain`. */
internal fun detectJvmToolchain(root: Path, moduleDir: String): Toolchain {
    var best: Pair<Int, String>? = null
    var old: Pair<Int, String>? = null
    var unknown: String? = null
    for ((n, file) in jvmToolchainCandidates(root, moduleDir)) {
        when {
            n == null -> if (unknown == null) unknown = file
            n < JDK_MIN_MAJOR -> if (old == null) old = n to file
            best == null || n > best.first -> best = n to file
        }
    }
    return when {
        best != null -> Toolchain(best.first, Messages.ProbeJdk.toolchainFrom(best.first, best.second))
        old != null -> Toolchain(
            null,
            Messages.ProbeJdk.notWrittenExistingToolchain(old.first, old.second),
        )
        unknown != null -> Toolchain(
            null,
            Messages.ProbeJdk.notWrittenSetsToolchain(unknown),
        )
        else -> Toolchain(null, Messages.ProbeJdk.notWrittenProjectSets)
    }
}

// ---------------------------------------------------------------- the katachi version

/** Where the katachi version came from. Only [LATEST] is not someone's choice, so KATACHI_MAVEN_LOCAL never skips its check. */
internal enum class VersionSource { EXPLICIT, CLI, LATEST }

/** The developer hook KATACHI_MAVEN_LOCAL. The kit's `maven_local_enabled`. */
internal fun ScriptContext.mavenLocalEnabled(): Boolean = env["KATACHI_MAVEN_LOCAL"] in setOf("1", "yes", "true")

/** Stops when [version] is older than katachi 0.3. The kit's `require_katachi_version`. */
internal fun ScriptContext.requireKatachiVersion(version: String, source: VersionSource) {
    if (source != VersionSource.LATEST && mavenLocalEnabled()) return
    val (major, minor) = majorMinor(version) ?: return
    if (major < KATACHI_MIN_MAJOR || (major == KATACHI_MIN_MAJOR && minor < KATACHI_MIN_MINOR)) {
        val min = "$KATACHI_MIN_MAJOR.$KATACHI_MIN_MINOR.0"
        die(Messages.ProbeJdk.katachiTooOldGuide(version, min))
    }
}

/** The katachi version this command was released with, or null for a build that does not know it. */
internal fun cliKatachiVersion(): String? = ScriptVersion.current().takeIf { it != ScriptVersion.UNKNOWN }

/** Whether [path] is a directory with at least one entry. */
internal fun Path.isNonEmptyDirectory(): Boolean = isDirectory() && Files.list(this).use { it.findFirst().isPresent }

/** The text of [path] or "" when it is not a readable file. */
internal fun Path.textOrEmpty(): String = if (isRegularFile()) runCatching { readText() }.getOrDefault("") else ""

internal fun Path.existsAsFile(): Boolean = exists() && isRegularFile()

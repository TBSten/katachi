package me.tbsten.katachi.script.internal

import java.io.IOException
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.readLines

// What a project has to have for katachi, and how the command finds out. Ported from the install
// kit's sh; each function names the shell function it replaces so the two can be read side by side.

/** katachi's artifacts are built with languageVersion 2.2; an older compiler cannot read their metadata. */
internal const val KOTLIN_MIN_MAJOR: Int = 2

internal const val KOTLIN_MIN_MINOR: Int = 2

/** The guide and what scaffold writes use katachi 0.3 features (`"Name".role { }`, capture binding, `-Dkatachi.maxViolations=all`). */
internal const val KATACHI_MIN_MAJOR: Int = 0

internal const val KATACHI_MIN_MINOR: Int = 3

/** Kotlin Gradle Plugin 2.2 needs at least this Gradle. */
internal const val KGP_MIN_GRADLE: String = "7.6.3"

/** The JDK katachi needs, both to run Gradle and as the N of `jvmToolchain(N)`. */
internal const val JDK_MIN_MAJOR: Int = 17

internal const val CATALOG_FILE: String = "gradle/libs.versions.toml"

internal enum class Dsl { KTS, GROOVY }

internal class GradleFile(val name: String, val dsl: Dsl)

/** settings.gradle(.kts) in [root], or stop. The kit's `require_gradle_root`. */
internal fun ScriptContext.requireGradleRoot(root: Path): GradleFile = when {
    root.resolve("settings.gradle.kts").isRegularFile() -> GradleFile("settings.gradle.kts", Dsl.KTS)
    root.resolve("settings.gradle").isRegularFile() -> GradleFile("settings.gradle", Dsl.GROOVY)
    else -> die(Messages.Probe.settingsGradleKtsSettings(fileUri(root)))
}

/** The root build file, or the name to create it under. The kit's `resolve_root_build_file`. */
internal fun rootBuildFile(root: Path, settings: GradleFile): GradleFile = when {
    root.resolve("build.gradle.kts").isRegularFile() -> GradleFile("build.gradle.kts", Dsl.KTS)
    root.resolve("build.gradle").isRegularFile() -> GradleFile("build.gradle", Dsl.GROOVY)
    settings.dsl == Dsl.GROOVY -> GradleFile("build.gradle", Dsl.GROOVY)
    else -> GradleFile("build.gradle.kts", Dsl.KTS)
}

// ---------------------------------------------------------------- git

/** Runs git in [dir]; null when git is not installed. */
internal fun runGit(dir: Path, vararg args: String): ProcessResult? = runProcess(listOf("git") + args, dir)

internal class ProcessResult(val status: Int, val stdout: String)

/** Runs [command] in [dir] with stderr dropped; null when the program is not there. */
internal fun runProcess(command: List<String>, dir: Path, timeoutSeconds: Long = 60): ProcessResult? = try {
    val process = ProcessBuilder(command)
        .directory(dir.toFile())
        .redirectError(ProcessBuilder.Redirect.DISCARD)
        .start()
    // Nothing for the program to read: close its stdin. (`/dev/null` is not there on Windows, where naming it fails the start.)
    process.outputStream.close()
    val output = process.inputStream.readBytes().toString(Charsets.UTF_8)
    if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
        process.destroyForcibly()
        null
    } else {
        ProcessResult(process.exitValue(), output)
    }
} catch (_: IOException) {
    null
}

/** The kit's `is_git_repo`. */
internal fun isGitRepo(dir: Path): Boolean = runGit(dir, "rev-parse", "--is-inside-work-tree")?.status == 0

/**
 * Whether git ignores the directory [path] (relative to [dir]); without git, a plain look at `.gitignore`. The kit's `path_is_ignored`.
 * It asks git with a trailing slash: without it, a `build/` line does not match a directory that does not exist yet.
 */
internal fun pathIsIgnored(dir: Path, path: String): Boolean {
    if (isGitRepo(dir)) return runGit(dir, "check-ignore", "-q", "${path.trimEnd('/')}/")?.status == 0
    val gitignore = dir.resolve(".gitignore")
    if (!gitignore.isRegularFile()) return false
    val pattern = runCatching { Regex("^/?$path/?$") }.getOrNull() ?: return false
    return gitignore.readLines().any { pattern.containsMatchIn(it) }
}

// ---------------------------------------------------------------- versions

/** "2.4.10" -> (2, 4). Suffixes such as -RC are dropped; null when unreadable. The kit's `kotlin_major_minor`. */
internal fun majorMinor(version: String): Pair<Int, Int>? {
    val match = Regex("^([0-9]+)\\.([0-9]+)").find(version) ?: return null
    return match.groupValues[1].toInt() to match.groupValues[2].toInt()
}

internal fun kotlinTooOld(version: String): Boolean {
    val (major, minor) = majorMinor(version) ?: return false
    return major < KOTLIN_MIN_MAJOR || (major == KOTLIN_MIN_MAJOR && minor < KOTLIN_MIN_MINOR)
}

/** Whether [a] is older than [b], looking at the first three numbers. The kit's `version_lt`. */
internal fun versionLt(a: String, b: String): Boolean {
    val x = a.split(".")
    val y = b.split(".")
    for (i in 0 until 3) {
        val p = x.getOrNull(i)?.let(::leadingNumber) ?: 0
        val q = y.getOrNull(i)?.let(::leadingNumber) ?: 0
        if (p < q) return true
        if (p > q) return false
    }
    return false
}

/** awk's `x + 0`: the leading digits of [text], 0 when there are none. */
private fun leadingNumber(text: String): Int = Regex("^[0-9]+").find(text.trim())?.value?.toIntOrNull() ?: 0

/** The Gradle wrapper's version from gradle-wrapper.properties; null when unreadable. */
internal fun detectGradleWrapperVersion(root: Path): String? {
    val file = root.resolve("gradle/wrapper/gradle-wrapper.properties")
    if (!file.isRegularFile()) return null
    val pattern = Regex("^\\s*distributionUrl\\s*=.*gradle-([0-9][0-9.]*[0-9A-Za-z.-]*)-(bin|all)\\.zip.*")
    return file.readLines().firstNotNullOfOrNull { pattern.find(it)?.groupValues?.get(1) }
}

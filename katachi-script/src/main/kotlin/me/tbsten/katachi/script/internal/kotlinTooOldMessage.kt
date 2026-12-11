package me.tbsten.katachi.script.internal

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.readLines

/**
 * Why an old Kotlin stops katachi and what to ask the user. doctor warns with it; scaffold stops with it. [file] is where
 * [version] was read, relative to [root]; null when it came from `--kotlin`.
 */
internal fun ScriptContext.kotlinTooOldMessage(root: Path, version: String, file: String?, forScaffold: Boolean): String {
    val gradle = detectGradleWrapperVersion(root)
    val min = "$KOTLIN_MIN_MAJOR.$KOTLIN_MIN_MINOR"
    val gradleLine = when {
        gradle == null -> pick(Messages.Probe.kotlinGradlePluginNeeds(min))

        versionLt(gradle, KGP_MIN_GRADLE) -> pick(Messages.Probe.gradleNeedsUpgradingToo(min, gradle))

        else -> pick(Messages.Probe.gradleRecentEnoughKotlin(gradle, min))
    }
    val whenLine = if (forScaffold) {
        pick(Messages.Probe.askUserWhenKotlin)
    } else {
        pick(Messages.Probe.scaffoldStepWillStop)
    }
    if (file == null) return pick(Messages.Probe.projectUsesKotlinKatachi(version, min, whenLine, gradleLine))
    return pick(Messages.Probe.projectUsesKotlinReadFrom(version, fileUri(root.resolve(file)), min, whenLine, gradleLine))
}

private val VERSION_TOKEN = "[0-9][0-9.]*[0-9A-Za-z.-]*"

/** The kit's `sed 's://.*::'`: everything from the first `//` on is dropped, URLs included. */
internal fun stripLineCommentNaive(line: String): String = line.substringBefore("//")

/** The kit's `sed -E 's#(^|[^:])//.*#\1#'`: a `//` not right after `:` starts a comment, so `https://` survives. */
internal fun stripLineComment(line: String): String = LINE_COMMENT.replaceFirst(line, "$1")

private val LINE_COMMENT = Regex("(^|[^:])//.*")

/** The Kotlin version a project uses, and the [file] it was read from (relative to the root). */
internal class DetectedKotlin(val version: String, val file: String)

/**
 * The Kotlin version the project uses: `kotlin = "..."` under `[versions]` of the catalog, then
 * the plugin declarations of the build files, then `kotlin.version` style keys of gradle.properties.
 * Null when none is readable. The kit's `detect_kotlin_version`.
 */
internal fun detectKotlinVersion(root: Path): DetectedKotlin? {
    val catalog = root.resolve(CATALOG_FILE)
    if (catalog.isRegularFile()) {
        var section = ""
        for (line in catalog.readLines()) {
            if (Regex("^\\s*\\[").containsMatchIn(line)) {
                section = line
                continue
            }
            if (Regex("^\\s*\\[versions]").containsMatchIn(section) && Regex("^\\s*kotlin\\s*=").containsMatchIn(line)) {
                val value = Regex("^[^=]*=\\s*\"").replaceFirst(line, "").let { if (it == line) it else it.substringBefore('"') }
                if (Regex("^[0-9]").containsMatchIn(value)) return DetectedKotlin(value, CATALOG_FILE)
                break
            }
        }
    }

    // findBuildFiles skips a directory it cannot read; a bare walk would stop doctor and scaffold on it.
    val buildFiles = findBuildFiles(root, skipModule = null, maxDepth = 3, otherBuilds = OtherBuilds(root)).sorted()
    val pluginLine = Regex("org\\.jetbrains\\.kotlin|kotlin\\(\"(jvm|android|multiplatform)\"\\)")
    val versionCall = Regex(".*version\\s*[(\"']{1,2}($VERSION_TOKEN).*")
    val classpath = Regex(".*kotlin-gradle-plugin:($VERSION_TOKEN).*")
    for (file in buildFiles) {
        for (raw in readLinesLenient(root.resolve(file))) {
            val line = stripLineCommentNaive(raw)
            if (!pluginLine.containsMatchIn(line)) continue
            versionCall.matchEntire(line)?.let { return DetectedKotlin(it.groupValues[1], file) }
            classpath.matchEntire(line)?.let { return DetectedKotlin(it.groupValues[1], file) }
        }
    }

    val properties = root.resolve("gradle.properties")
    if (properties.isRegularFile()) {
        val key = Regex("^\\s*(kotlin\\.version|kotlinVersion|kotlin_version)\\s*=\\s*($VERSION_TOKEN).*")
        properties.readLines().firstNotNullOfOrNull { key.matchEntire(it)?.groupValues?.get(2) }?.let { return DetectedKotlin(it, "gradle.properties") }
    }
    return null
}

internal fun readLinesLenient(file: Path): List<String> = runCatching { String(Files.readAllBytes(file), Charsets.UTF_8).lines() }.getOrDefault(emptyList())

// ---------------------------------------------------------------- JDK / toolchain

/** The major of the `java` executable at [java]: 21 for 21.0.9, 8 for 1.8.0_402. Null when unreadable. */
internal fun javaMajorOf(java: Path): Int? {
    val result = try {
        val process = ProcessBuilder(java.toString(), "-version").redirectErrorStream(true).start()
        val text = process.inputStream.readBytes().toString(Charsets.UTF_8)
        process.waitFor(30, TimeUnit.SECONDS)
        text
    } catch (_: IOException) {
        return null
    }
    val pattern = Regex("^.*version \"([0-9]+)\\.?([0-9]*).*\".*")
    val match = result.lineSequence().firstNotNullOfOrNull { pattern.matchEntire(it) } ?: return null
    val a = match.groupValues[1]
    val b = match.groupValues[2]
    return if (a == "1" && b.isNotEmpty()) b.toIntOrNull() else a.toIntOrNull()
}

/**
 * [source] is null when no JDK was found, and [notFound] says why. [fromPath]: the answer came from looking for java on
 * PATH (found or not), so a JAVA_HOME set in the shell would change it.
 */
internal class GradleJdk(
    val major: Int?,
    val source: Msg?,
    val notFound: Msg = Messages.ProbeJdk.couldNotFindJdk,
    val fromPath: Boolean = false,
    /** The shell's JAVA_HOME points where there is no `bin/java`: `./gradlew` stops there, so the check stops too. */
    val invalidJavaHome: Boolean = false,
) {
    /** What `doctor` must not call "everything is available": Gradle cannot run, or runs on a JDK older than katachi needs. */
    val needsAttention: Boolean get() = invalidJavaHome || source == null || major == null || major < JDK_MIN_MAJOR
}

/**
 * Set by `bin/katachi` to the JAVA_HOME it was started with, empty when that was unset or empty: Homebrew's `kotlin`
 * fills such a JAVA_HOME with its own openjdk before this JVM starts. `bin/katachi` writes this same name (keep the two in sync).
 */
internal const val SHELL_JAVA_HOME_ENV: String = "KATACHI_SHELL_JAVA_HOME"

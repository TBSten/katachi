package me.tbsten.katachi.script.internal

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.isExecutable
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.readLines

/**
 * macOS's `/usr/bin/java`: a stub that runs the JDK [javaHome] picks, and opens a dialog to install one when there is none.
 * [ScriptContext.macOsJavaStub] is null elsewhere, where `/usr/bin/java` belongs to a JDK.
 */
internal class MacOsJavaStub(private val stub: Path, val javaHome: Path) {
    fun isStub(java: Path): Boolean = try {
        Files.isSameFile(java, stub)
    } catch (_: IOException) {
        false
    }

    /** The home of the JDK the stub runs; null when there is none. */
    fun defaultJdkHome(dir: Path): String? = runProcess(listOf(javaHome.toString(), "--failfast"), dir)
        ?.takeIf { it.status == 0 }
        ?.stdout?.lineSequence()?.map(String::trim)?.firstOrNull(String::isNotEmpty)

    companion object {
        fun onThisHost(): MacOsJavaStub? = if (System.getProperty("os.name").orEmpty().startsWith("Mac")) {
            MacOsJavaStub(Path("/usr/bin/java"), Path("/usr/libexec/java_home"))
        } else {
            null
        }
    }
}

/**
 * The JDK ./gradlew in the user's shell runs on, in Gradle's own order: the daemon toolchain, org.gradle.java.home,
 * the shell's JAVA_HOME, then java on PATH. The kit's `detect_gradle_jdk`.
 */
internal fun ScriptContext.detectGradleJdk(root: Path): GradleJdk {
    // ./gradlew checks the shell's JAVA_HOME before it reads any Gradle setting, and stops on one with no bin/java.
    // An empty SHELL_JAVA_HOME_ENV is a shell without JAVA_HOME, not a reason to read the JAVA_HOME `kotlin` filled in.
    val shellJavaHome = (env[SHELL_JAVA_HOME_ENV] ?: env["JAVA_HOME"])?.takeIf { it.isNotEmpty() }
    if (shellJavaHome != null && !javaIn(shellJavaHome).isExecutable()) {
        return GradleJdk(null, null, Messages.ProbeJdk.invalidJavaHome(shellJavaHome), invalidJavaHome = true)
    }
    val daemon = root.resolve("gradle/gradle-daemon-jvm.properties")
    if (daemon.isRegularFile()) {
        val pattern = Regex("^\\s*toolchainVersion\\s*=\\s*([0-9]+).*")
        daemon.readLines().firstNotNullOfOrNull { pattern.matchEntire(it)?.groupValues?.get(1) }?.let {
            return GradleJdk(it.toInt(), Messages.ProbeJdk.toolchainversionGradleGradleDaemon)
        }
    }
    val gradleHome = gradlePropertiesJavaHome(root)
    if (gradleHome != null && javaIn(gradleHome).isExecutable()) {
        return GradleJdk(javaMajorOf(javaIn(gradleHome)), Messages.ProbeJdk.gradleJavaHome(gradleHome))
    }
    val javaHome = shellJavaHome
    if (javaHome != null && javaIn(javaHome).isExecutable()) {
        return GradleJdk(javaMajorOf(javaIn(javaHome)), Messages.ProbeJdk.javaHome(javaHome))
    }
    val onPath = findOnPath("java") ?: return GradleJdk(null, null, fromPath = true)
    val macOs = macOsJavaStub
    if (macOs != null && macOs.isStub(onPath)) {
        val home = macOs.defaultJdkHome(root)
            ?: return GradleJdk(null, null, Messages.ProbeJdk.couldNotFindJdkMacOs(onPath, macOs.javaHome), fromPath = true)
        return GradleJdk(javaMajorOf(javaIn(home)), Messages.ProbeJdk.javaPathMacOs(onPath, macOs.javaHome, home), fromPath = true)
    }
    return GradleJdk(javaMajorOf(onPath), Messages.ProbeJdk.javaPath(onPath), fromPath = true)
}

/** The kit's `command -v`. */
internal fun ScriptContext.findOnPath(program: String): Path? {
    // Windows names the variable `Path` and the environment of a child there is case-insensitive; the Map from System.getenv() is not.
    val path = env["PATH"] ?: env.entries.firstOrNull { it.key.equals("PATH", ignoreCase = true) }?.value ?: ""
    val names = executableNames(program, windows, env["PATHEXT"])
    return path.split(pathSeparatorOf(windows)).filter { it.isNotEmpty() }
        .flatMap { dir -> names.map { Path(dir, it) } }
        .firstOrNull { it.isRegularFile() && it.isExecutable() }
}

private fun ScriptContext.gradlePropertiesJavaHome(root: Path): String? {
    val home = (if (windows) env["USERPROFILE"] else env["HOME"]) ?: env["HOME"] ?: ""
    val userHome = env["GRADLE_USER_HOME"]?.takeIf { it.isNotEmpty() } ?: "$home/.gradle"
    for (file in listOf(root.resolve("gradle.properties"), Path(userHome, "gradle.properties"))) {
        if (!file.isRegularFile()) continue
        val pattern = Regex("^\\s*org\\.gradle\\.java\\.home\\s*=\\s*(.*)")
        file.readLines().firstNotNullOfOrNull { pattern.matchEntire(it)?.groupValues?.get(1) }?.takeIf { it.isNotEmpty() }?.let { return it }
    }
    return null
}

/** Stops when Gradle's JDK is older than 17; only warns when it cannot be found or read. The kit's `check_gradle_jdk`. */
internal fun ScriptContext.checkGradleJdk(root: Path, jdk: GradleJdk = detectGradleJdk(root)) {
    if (jdk.invalidJavaHome) die(jdk.notFound)
    if (jdk.source == null) {
        warn(withKatachiJdkHint(jdk.notFound, jdk))
        return
    }
    val from = pick(jdk.source)
    if (jdk.major == null) {
        warn(Messages.ProbeJdk.couldNotReadVersion(from))
        return
    }
    if (jdk.major < JDK_MIN_MAJOR) {
        die(withKatachiJdkHint(Messages.ProbeJdk.jdkRunsGradleKatachi(jdk.major, jdk.source), jdk))
    }
    note(Messages.ProbeJdk.gradleSJdk(jdk.major, jdk.source))
}

/**
 * [message] and, when exporting JAVA_HOME would fix it, the JDK katachi runs on: [jdk] came from looking for java on PATH,
 * found or not (the daemon toolchain and org.gradle.java.home come before JAVA_HOME), the shell has no JAVA_HOME (so JAVA_HOME is the one Homebrew's `kotlin`
 * filled in to run katachi), and that JDK is 17 or later.
 */
private fun ScriptContext.withKatachiJdkHint(message: Msg, jdk: GradleJdk): Msg {
    if (!jdk.fromPath || env[SHELL_JAVA_HOME_ENV] != "") return message
    val home = env["JAVA_HOME"]?.takeIf { it.isNotEmpty() } ?: return message
    val major = javaMajorOf(javaIn(home))?.takeIf { it >= JDK_MIN_MAJOR } ?: return message
    return Messages.ProbeJdk.katachiRunsOnJdk(message, major, home, shellQuote(home))
}

/** The leading number of `libs.versions.<accessor>` under `[versions]`; null when unreadable. The kit's `catalog_version_number`. */
internal fun catalogVersionNumber(root: Path, accessor: String): String? {
    val catalog = root.resolve(CATALOG_FILE)
    if (!catalog.isRegularFile()) return null
    fun norm(s: String) = s.replace(Regex("[-_.]"), ".")
    var section = ""
    for (raw in catalog.readLines()) {
        val line = raw.substringBefore('#')
        if (Regex("^\\s*\\[").containsMatchIn(line)) {
            section = line
            continue
        }
        if (!Regex("^\\s*\\[versions]").containsMatchIn(section) || !line.contains('=')) continue
        val key = line.replace(Regex("\\s*=.*"), "").replace(Regex("[\\s\"']"), "")
        if (norm(key) != norm(accessor)) continue
        val value = line.replaceFirst(Regex("^[^=]*=\\s*"), "")
        Regex("^[\"']([0-9]+)").find(value)?.let { return it.groupValues[1] }
    }
    return null
}

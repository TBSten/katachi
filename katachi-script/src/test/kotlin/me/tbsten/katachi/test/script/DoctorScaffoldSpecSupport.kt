package me.tbsten.katachi.test.script

import java.io.File
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.createDirectories
import kotlin.io.path.createParentDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.setPosixFilePermissions
import kotlin.io.path.writeText
import me.tbsten.katachi.script.internal.MacOsJavaStub
import me.tbsten.katachi.script.internal.SHELL_JAVA_HOME_ENV

// Projects, JDKs and PATHs that DoctorSpec, DoctorGradleJdkSpec, DoctorJavaHomeHintSpec and the Scaffold*Spec run against.

/** Gives the project a `buildSrc` on Gradle's kotlin-dsl whose dependencies block holds [dependency]. */
internal fun Path.withBuildSrcDependency(dependency: String) {
    // Built line by line: a multi-line [dependency] inside a trimIndent template would change the indent it trims.
    val build = listOf("plugins {", "    `kotlin-dsl`", "}", "", "dependencies {", dependency.prependIndent("    "), "}")
        .joinToString("\n", postfix = "\n")
    resolve("buildSrc").createDirectories().resolve("build.gradle.kts").writeText(build)
}

/** A Gradle root with the Kotlin JVM plugin and the JDK [toolchain] pinned in gradle-daemon-jvm.properties (none when null). */
internal fun gradleProjectWithToolchain(toolchain: Int?, kotlin: String = "2.4.10"): Path {
    val project = createTempDirectory("katachi-project-")
    project.resolve("settings.gradle.kts").writeText("rootProject.name = \"p\"\n")
    project.resolve("build.gradle.kts").writeText("plugins {\n    kotlin(\"jvm\") version \"$kotlin\" apply false\n}\n")
    if (toolchain != null) {
        project.resolve("gradle").createDirectories().resolve("gradle-daemon-jvm.properties").writeText("toolchainVersion=$toolchain\n")
    }
    return project
}

/** A JDK home whose `bin/java -version` says [major], the way Homebrew's openjdk says `openjdk version "27"`. */
internal fun fakeJdk(major: Int): Path {
    val home = createTempDirectory("katachi-jdk-$major-")
    home.resolve("bin").createDirectories().resolve("java").writeScript(
        """
        #!/bin/sh
        echo 'openjdk version "$major" 2026-09-15' >&2
        """.trimIndent(),
    )
    return home
}

/**
 * What katachi-script gets from `bin/katachi` under Homebrew's `kotlin`: JAVA_HOME is a JDK 27 `kotlin` filled in,
 * [shellJavaHome] is what `bin/katachi` passed on (null: started without it), and java on PATH is [pathJava]'s.
 */
internal fun underHomebrewKotlin(shellJavaHome: String?, pathJava: Path): Map<String, String> = buildMap {
    put("JAVA_HOME", fakeJdk(27).toString())
    if (shellJavaHome != null) put(SHELL_JAVA_HOME_ENV, shellJavaHome)
    put("PATH", "${pathWithGit()}${File.pathSeparator}${pathJava.resolve("bin")}")
    // org.gradle.java.home of the machine's own gradle.properties would come before JAVA_HOME.
    put("GRADLE_USER_HOME", createTempDirectory("katachi-gradle-user-home-").toString())
}

/**
 * macOS's `/usr/bin/java` stub, alone on PATH with git, and the java_home it asks. The stub records that it ran and says
 * JDK 8, so a lookup that runs it reads the wrong JDK. java_home answers [defaultJdk], or fails as it does without a JDK.
 */
internal class FakeMacOsJava(val defaultJdk: Path?) {
    private val dir = createTempDirectory("katachi-macos-")
    private val ranMarker = dir.resolve("stub-ran")
    private val javaHomeArgsFile = dir.resolve("java_home-args")
    val java: Path = dir.resolve("bin").createDirectories().resolve("java")
    val javaHome: Path = dir.resolve("java_home")
    val stub = MacOsJavaStub(java, javaHome)
    private val path = "${pathWithGit()}${File.pathSeparator}${java.parent}"

    init {
        java.writeScript(
            """
            #!/bin/sh
            : > '$ranMarker'
            echo 'java version "1.8.0_402"' >&2
            """.trimIndent(),
        )
        val answer = if (defaultJdk != null) "echo '$defaultJdk'" else "echo 'Unable to locate a Java Runtime.' >&2; exit 1"
        javaHome.writeScript(
            """
            #!/bin/sh
            echo "$*" > '$javaHomeArgsFile'
            $answer
            """.trimIndent(),
        )
    }

    fun env(): Map<String, String> = mapOf("PATH" to path, "GRADLE_USER_HOME" to dir.resolve("gradle-user-home").toString())

    fun stubRan(): Boolean = ranMarker.exists()

    /** The arguments java_home got, or null when it was not run. */
    fun javaHomeArgs(): String? = javaHomeArgsFile.takeIf { it.exists() }?.readText()?.trim()
}

internal fun Path.writeScript(text: String) {
    writeText(text + "\n")
    setPosixFilePermissions(PosixFilePermissions.fromString("rwxr-xr-x"))
}

/** A PATH holding only a `git`, so that doctor's check for it does not depend on the machine. */
internal fun pathWithGit(): Path {
    val bin = createTempDirectory("katachi-bin-")
    bin.resolve("git").writeText("#!/bin/sh\nexit 0\n")
    bin.resolve("git").setPosixFilePermissions(PosixFilePermissions.fromString("rwxr-xr-x"))
    return bin
}

/** The ProjectArchitectureTest.kt `scaffold` writes for `--package com.example`. */
internal fun Path.architectureTest(): Path = resolve("architecture-test/src/test/kotlin/com/example/test/architecture/ProjectArchitectureTest.kt")

internal fun Path.writeFile(relative: String, text: String) {
    resolve(relative).createParentDirectories().writeText(text)
}

internal fun javaHome(): Map<String, String> = mapOf("JAVA_HOME" to System.getProperty("java.home"))

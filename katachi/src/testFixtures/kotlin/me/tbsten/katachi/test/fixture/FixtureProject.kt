package me.tbsten.katachi.test.fixture

import java.io.File
import java.util.concurrent.atomic.AtomicInteger

// NOTE: このパッケージを `me.tbsten.katachi.test.` の外に移してはいけない。
// captureDeclarationSite() は `me.tbsten.katachi.` を読み飛ばし、`me.tbsten.katachi.test.`
// だけを例外にしている（DeclarationSite.kt）。外に置くとスペックのフレームと区別できず、
// 宣言位置が kotest 内部を指す。

// One directory per JVM: Gradle runs the tests of several modules at once, and each JVM numbers
// its fixtures from 1.
private val FIXTURE_ROOT: File by lazy {
    File(repositoryRoot(), ".local/tmp/katachi-fixtures/${ProcessHandle.current().pid()}")
}

private val fixtureNumber = AtomicInteger(0)

// Under Gradle the working directory is the module's, but a spec run from an IDE may start
// anywhere, so the files that only the repository root holds are the marker.
private fun repositoryRoot(): File {
    var directory: File? = File("").absoluteFile
    while (directory != null) {
        val isRoot = File(directory, "settings.gradle.kts").isFile &&
            File(directory, "gradlew").isFile &&
            File(directory, "katachi").isDirectory
        if (isRoot) return directory
        directory = directory.parentFile
    }
    return File("").absoluteFile
}

/**
 * Writes [files] into a throwaway project on the real file system, runs [use] against it, and
 * deletes it again, whether [use] returned or threw.
 *
 * For a spec that has to hand katachi something to read from disk: Konsist and Konture parse
 * from disk, and katachi finds a project root by walking up from a directory, so neither can be
 * given a fake.
 *
 * ## The fixture is a project of its own
 * The directory gets a `gradlew`, so `findProjectRoot` stops there instead of climbing out into
 * this repository. The paths in a report are therefore relative to the fixture.
 *
 * ## Where it is written
 * Under `.local/tmp/katachi-fixtures/`, which is git ignored, in a directory per JVM so that the
 * modules Gradle tests at the same time never share one.
 *
 * ## Example 1: check one file
 * ```kt
 * fixtureProject("config/app.json" to """{ "name": "app" }""") { root ->
 *     projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck()).shouldBeEmpty()
 * }
 * ```
 *
 * ## Example 2: several files, some in directories
 * ```kt
 * fixtureProject(
 *     "src/main/kotlin/com/example/User.kt" to "package com.example\n\nclass User\n",
 *     "src/main/kotlin/com/example/Order.kt" to "package com.example\n\nclass Order\n",
 * ) { root ->
 *     val userFile = root.fixturePath("src/main/kotlin/com/example/User.kt")
 * }
 * ```
 *
 * @param files project relative path to contents. Parent directories are created.
 * @param use what to do with the fixture root, which is absolute.
 */
public fun <T> fixtureProject(vararg files: Pair<String, String>, use: (File) -> T): T {
    val root = File(FIXTURE_ROOT, fixtureNumber.incrementAndGet().toString())
    root.deleteRecursively()
    root.mkdirs()
    // The project root marker. Contents do not matter: katachi looks for the name.
    File(root, "gradlew").writeText("#!/bin/sh\n")
    for ((path, contents) in files) {
        val file = File(root, path)
        file.parentFile?.mkdirs()
        file.writeText(contents)
    }
    return try {
        use(root)
    } finally {
        root.deleteRecursively()
        // The per-JVM directory goes with its last fixture; `delete` refuses one that is not empty.
        FIXTURE_ROOT.delete()
    }
}

/**
 * The absolute, `/` separated path of [relative] inside this fixture root.
 *
 * ## Example 1: the path a report of Konsist names
 * ```kt
 * fixtureProject("src/User.kt" to "class User\n") { root ->
 *     root.fixturePath("src/User.kt") // "/…/.local/tmp/katachi-fixtures/123/1/src/User.kt"
 * }
 * ```
 */
public fun File.fixturePath(relative: String): String =
    File(this, relative).absolutePath.replace(File.separatorChar, '/')

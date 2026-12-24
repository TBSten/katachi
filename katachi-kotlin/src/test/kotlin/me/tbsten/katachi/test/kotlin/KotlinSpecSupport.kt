package me.tbsten.katachi.test.kotlin

import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.ArchitectureScope
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngine
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineLoader
import java.io.File
import java.nio.file.Files

/*
 * NOTE: このパッケージを `me.tbsten.katachi.kotlin.…` にしてはいけない。宣言元の行
 * （DeclarationSite.capture()）は `me.tbsten.katachi.test.` のフレームしか利用者のものと見なさない。
 */

/** The engine the build set up for this test task, which every spec here shares. */
internal fun engine(): KotlinEngine =
    KotlinEngineLoader.shared() ?: throw AssertionError("The test task did not set ${KotlinEngineLoader.CLASSPATH_PROPERTY}.")

/**
 * Writes [files] into a fresh project of its own (a `gradlew` marks its root), runs [use] against it, and deletes it.
 *
 * On the real file system because the engine opens the files itself.
 */
internal fun <T> fixtureProject(vararg files: Pair<String, String>, use: (File) -> T): T {
    val root = Files.createTempDirectory("katachi-kotlin-fixture").toFile().canonicalFile
    File(root, "gradlew").writeText("#!/bin/sh\n")
    for ((path, contents) in files) {
        val file = File(root, path)
        file.parentFile?.mkdirs()
        file.writeText(contents.trimIndent())
    }
    return try {
        use(root)
    } finally {
        root.deleteRecursively()
    }
}

/** [definition] checked with `FileConstraintCheck()` over a throwaway project holding [files]. */
internal fun kotlinReferencesRun(
    vararg files: Pair<String, String>,
    definition: ArchitectureScope.() -> Unit,
): List<Violation> = fixtureProject(*files) { root ->
    val projectArchitecture = architecture {
        this.files = wholeTree()
        "Root".role { layout { "gradlew".file() } }
        definition()
    }
    projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
}

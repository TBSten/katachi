@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package me.tbsten.katachi.test.konture

import io.github.baole.konture.FileDeclaration
import io.github.baole.konture.Konture
import io.github.baole.konture.Module
import io.github.baole.konture.ProjectGraph
import io.github.baole.konture.SourceSet
import io.github.baole.konture.SourceSetId
import io.github.baole.konture.SourceSetKind
import io.github.baole.konture.SourceSetRole
import io.github.baole.konture.core.KontureLogger
import io.github.baole.konture.core.model.Severity
import io.github.baole.konture.impl.PsiParser
import io.github.baole.konture.impl.psi.MapSymbolLookup
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import java.util.zip.ZipFile

/** A public class whose name no other spec of this module rejects, so that (21) records a new violation. */
internal val ONLY_HERE_KT: String = """
    package com.example

    class OnlyInAssumptionTwentyOne
""".trimIndent() + "\n"

/** Where Konture's jar is, found from any class in it. */
internal val KONTURE_PACKAGE_DIRECTORY: String = "io/github/baole/konture/"

/**
 * Every file facade class (`*Kt`) directly in the `io.github.baole.konture` package, read from
 * Konture's jar so that an entry point added in a new file is noticed.
 */
internal fun kontureFacadeClasses(): List<Class<*>> {
    val jar = File(Konture::class.java.protectionDomain.codeSource.location.toURI())
    return ZipFile(jar).use { zip ->
        zip.entries().asSequence()
            .map { it.name }
            .filter {
                it.startsWith(KONTURE_PACKAGE_DIRECTORY) &&
                    it.endsWith("Kt.class") &&
                    '/' !in it.removePrefix(KONTURE_PACKAGE_DIRECTORY)
            }
            .map { Class.forName(it.removeSuffix(".class").replace('/', '.')) }
            .toList()
    }
}

/** `name(ParamType, ParamType)`, the shape both sides of (11) are compared in. */
internal fun java.lang.reflect.Method.signature(): String =
    "$name(${parameterTypes.joinToString(", ") { it.simpleName }})"

/** [block] with `Konture.failOnSeverity` set to [severity] on this thread, and put back afterwards. */
internal fun <T> withFailOnSeverity(severity: Severity?, block: () -> T): T {
    val before = Konture.failOnSeverity
    Konture.failOnSeverity = severity
    return try {
        block()
    } finally {
        Konture.failOnSeverity = before
    }
}

/** The one source set the backend stamps every file with, spelled as `KontureGraphs.kt` spells it. */
internal val MAIN: SourceSetId = SourceSetId(":", "main", SourceSetKind.JVM, SourceSetRole.PRODUCTION)

/** A graph of exactly [relativePaths] under [root], built the way the backend builds it. */
internal fun graphOf(root: File, vararg relativePaths: String): ProjectGraph {
    val files = relativePaths.map { File(root, it) }
    val lookup = MapSymbolLookup(PsiParser.getDeclaredClassFqNames(files), PsiParser.getDeclaredTypeAliases(files))
    val parsed = files.map { file ->
        val declaration = PsiParser.parseFile(file, lookup).shouldBeInstanceOf<FileDeclaration>()
        declaration.copy(sourceSets = listOf(MAIN), usages = declaration.usages.map { it.copy(sourceSets = listOf(MAIN)) })
    }
    val module = Module(
        buildId = ":",
        path = ":",
        projectDir = root.absolutePath,
        appliedPlugins = emptyList(),
        sourceSets = listOf(SourceSet(name = "main", kind = "KOTLIN_JVM", production = true, srcDirs = emptyList())),
        dependencies = emptyList(),
        files = parsed,
    )
    return ProjectGraph(mapOf(":" to listOf(module)))
}

/** Konture's audit mode for one block, by hand: what `audited { }` does, spelled out so (3)-(7) measure Konture alone. */
internal fun <T> audit(block: () -> T): T {
    val severity = Konture.failOnSeverity
    Konture.failOnSeverity = null
    return try {
        silently(block)
    } finally {
        Konture.failOnSeverity = severity
    }
}

/** [block] with Konture's logger swallowed, so a measured violation does not print to stdout. */
internal fun <T> silently(block: () -> T): T {
    val logger = KontureLogger.logger
    KontureLogger.logger = { _, _, _ -> }
    return try {
        block()
    } finally {
        KontureLogger.logger = logger
    }
}

/** Refers to `PublicThing` by its simple name, without an import: resolvable only through a symbol lookup. */
internal val USES_SIBLING_KT: String = """
    package com.example

    class UsesSibling {
        fun thing(): PublicThing = PublicThing()
    }
""".trimIndent() + "\n"

/** A top level function on line 3 and a top level property on line 5. */
internal val TOP_LEVEL_KT: String = """
    package com.example

    fun topLevel() = Unit

    val topLevelValue: Int = 0
""".trimIndent() + "\n"

internal val SUPPRESSED_CLASS_KT: String = """
    package com.example

    @Suppress("konture:classes.rule")
    class Suppressed
""".trimIndent() + "\n"

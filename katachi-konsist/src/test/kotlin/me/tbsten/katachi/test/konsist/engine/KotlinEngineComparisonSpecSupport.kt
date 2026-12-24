@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.konsist.engine

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineSessionRequest
import me.tbsten.katachi.kotlin.engine.internal.KotlinReferenceDepth
import me.tbsten.katachi.test.konsist.declarations.readCase
import me.tbsten.katachi.test.konsist.declarations.readFileOf
import me.tbsten.katachi.test.pbt.PBT_SEED
import java.io.File
import java.nio.file.Files
import kotlin.random.Random

// The files of `KtFileContentReadingPropertySpec`, written out: every way of writing a declaration it knows.
internal fun generatedParity(count: Int) {
    val directory = Files.createTempDirectory("katachi-generated").toFile()
    val random = Random(PBT_SEED)
    val generated = List(count) { index -> File(directory, "Generated$index.kt").apply { writeText(readFileOf(random.readCase()).text) } }
    parity(directory, generated) { it.name }
    directory.deleteRecursively()
}

internal fun parity(root: File, files: List<File>, pathOf: (File) -> String) {
    val engine = loadedEngine()
    val byCategory = LinkedHashMap<String, MutableList<String>>()
    var differing = 0
    var unexplained = 0
    var facts = 0
    var declarations = 0
    var konsistNanos = 0L
    var engineNanos = 0L
    for (file in files) {
        val path = pathOf(file)
        var mark = System.nanoTime()
        val konsist = runCatching { konsistFactsOf(file, path) }
        konsistNanos += System.nanoTime() - mark
        mark = System.nanoTime()
        val read = runCatching { engineFactsOf(engine, file, path) }
        engineNanos += System.nanoTime() - mark
        val left = konsist.getOrNull()
        val right = read.getOrNull()
        if (left == null || right == null) {
            byCategory.getOrPut(if (left == null) "Konsist threw" else "the engine threw") { ArrayList() } +=
                "$path: ${(konsist.exceptionOrNull() ?: read.exceptionOrNull())?.toString()?.take(MESSAGE_LENGTH)}"
            differing++
            unexplained++
            continue
        }
        facts += factCountOf(left)
        declarations += factsByKey(left).keys.count { it.endsWith("|declared") }
        val differences = differencesOf(left, right, file.readText())
        if (differences.isNotEmpty()) differing++
        for (difference in differences) {
            if (difference.knownCause == null) unexplained++
            byCategory.getOrPut("${difference.category} (${difference.knownCause ?: "not explained"})") { ArrayList() } += "$path $difference"
        }
    }
    println("== parity over ${files.size} files under file://$root ")
    println("declarations: $declarations, facts compared: $facts")
    println("files that read the same: ${files.size - differing}, files that differ: $differing, differences not explained: $unexplained")
    println("reading time in this JVM: Konsist ${konsistNanos / 1_000_000} ms, engine ${engineNanos / 1_000_000} ms")
    for ((category, found) in byCategory.entries.sortedByDescending { it.value.size }) {
        println("-- $category: ${found.size}")
        found.take(EXAMPLES).forEach { println("  $it") }
    }
}

// File-to-file edges off the imports alone (a name index, nothing resolved) against those off resolved references: what
// only resolving sees is what a rule between roles would miss without it, what only the imports see is one the engine misses.
internal fun edges(files: List<File>, pathOf: (File) -> String) {
    val engine = loadedEngine()
    var mark = System.nanoTime()
    val facts = files.associate { it.path to engine.readSyntax(it.path, it.readText()) }
    val declaring = HashMap<String, MutableSet<String>>()
    for ((path, read) in facts) {
        for (declaration in read.declarations) {
            declaring.getOrPut(listOfNotNull(read.packageName, declaration.name).joinToString(".")) { LinkedHashSet() } += path
        }
    }
    var starImports = 0
    val byImports = LinkedHashSet<Pair<String, String>>()
    for ((path, read) in facts) {
        for (import in read.imports) {
            if (import.isWildcard) {
                starImports++
                continue
            }
            val segments = import.path.split('.')
            val target = (segments.size downTo 1).firstNotNullOfOrNull { declaring[segments.take(it).joinToString(".")] }.orEmpty()
            target.filter { it != path }.forEach { byImports += path to it }
        }
    }
    val importsMillis = millisSince(mark)

    mark = System.nanoTime()
    val session = engine.openSession(KotlinEngineSessionRequest(files.map { it.path }, emptyList(), System.getProperty("java.home")))
    fun resolved(depth: KotlinReferenceDepth): Set<Pair<String, String>> =
        files.flatMapTo(LinkedHashSet()) { file -> session.referencesOf(file.path, depth).mapNotNull { it.targetFile?.let { target -> file.path to target } } }
    val bySignatures = resolved(KotlinReferenceDepth.Signatures)
    val signaturesMillis = millisSince(mark)
    mark = System.nanoTime()
    val byBodies = resolved(KotlinReferenceDepth.Bodies)
    val bodiesMillis = millisSince(mark)

    fun show(edge: Pair<String, String>): String = "${pathOf(File(edge.first))} -> ${pathOf(File(edge.second))}"
    println("== edges between ${files.size} files")
    println("off the imports alone: ${byImports.size} edges in $importsMillis ms (star imports left out: $starImports)")
    println("off resolved signatures: ${bySignatures.size} edges in $signaturesMillis ms")
    println("off resolved bodies: ${byBodies.size} edges in $bodiesMillis ms more")
    println("only resolving the bodies sees: ${(byBodies - byImports).size}, of which between two packages: " +
        (byBodies - byImports).count { (from, to) -> facts[from]?.packageName != facts[to]?.packageName })
    (byBodies - byImports).filter { (from, to) -> facts[from]?.packageName != facts[to]?.packageName }.take(EDGE_EXAMPLES).forEach { println("  ${show(it)}") }
    println("only resolving the signatures sees: ${(bySignatures - byImports).size}")
    println("only the imports see: ${(byImports - byBodies).size}")
    (byImports - byBodies).take(EDGE_EXAMPLES).forEach { println("  ${show(it)}") }
}

private const val EDGE_EXAMPLES: Int = 12

private const val EXAMPLES: Int = 4


private const val MESSAGE_LENGTH: Int = 200

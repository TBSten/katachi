@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.konsist.engine

import com.lemonappdev.konsist.core.util.KotlinFileParser
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.KtFileFacts
import me.tbsten.katachi.konsist.declarations.internal.ktFileFactsOf
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngine
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineLoader
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineSessionRequest
import me.tbsten.katachi.kotlin.engine.internal.KotlinReferenceDepth
import java.io.File
import java.lang.management.ManagementFactory
import java.lang.management.MemoryType
import kotlin.system.exitProcess

private val SKIPPED_DIRECTORIES: Set<String> = setOf("build", ".gradle", ".local", ".git", ".kotlin", ".idea", "node_modules")

internal fun kotlinFilesUnder(root: File): List<File> =
    root.walkTopDown().onEnter { it.name !in SKIPPED_DIRECTORIES }.filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.toList()

internal fun konsistFactsOf(file: File, path: String): KtFileFacts = ktFileFactsOf(KotlinFileParser.getKoFile(file), path)

internal fun engineFactsOf(engine: KotlinEngine, file: File, path: String): KtFileFacts = engine.readSyntax(path, file.readText()).asKtFileFacts()

internal fun millisSince(start: Long): Long = (System.nanoTime() - start) / 1_000_000

private fun peakHeapMegabytes(): Long =
    ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP }.sumOf { it.peakUsage.used } / (1024 * 1024)

// Linux only: the high-water mark of the resident set, which also counts the metaspace the classes of each side take.
private fun peakResidentMegabytes(): Long? =
    File("/proc/self/status").takeIf { it.isFile }?.readLines()
        ?.firstOrNull { it.startsWith("VmHWM:") }?.filter { it.isDigit() }?.toLongOrNull()?.div(1024)

private fun liveHeapMegabytes(): Long {
    System.gc()
    return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } / (1024 * 1024)
}

private fun report(mode: String, files: Int, lines: List<String>) {
    println("== $mode over $files files")
    lines.forEach(::println)
    println("peak heap: ${peakHeapMegabytes()} MB, peak resident: ${peakResidentMegabytes()} MB, live heap after GC: ${liveHeapMegabytes()} MB")
    println("threads still alive that are not daemons: ${Thread.getAllStackTraces().keys.filter { it.isAlive && !it.isDaemon }.map { it.name }.sorted()}")
}

internal fun loadedEngine(): KotlinEngine =
    KotlinEngineLoader.shared() ?: throw IllegalStateException("${KotlinEngineLoader.CLASSPATH_PROPERTY} is not set.")

// `./gradlew :katachi-konsist:measureKotlinEngine -Pmeasure="<mode> <root> [limit]"`: one mode per JVM, so that a first
// read is measured in a JVM that has loaded neither Konsist nor the engine.
fun main(args: Array<String>) {
    val mode = args.getOrNull(0) ?: "parity"
    if (mode.startsWith("exit-")) {
        // Returns as a program without `exitProcess` would, to see whether the JVM then ends by itself.
        exitCheck(mode, File(args.getOrNull(1) ?: ".").canonicalFile)
        return
    }
    // The platform under the engine keeps pool threads that are not daemons, so a `main` that only returns, or throws,
    // leaves the JVM running: every other mode ends the process itself, whatever happened.
    val failure = runCatching { measure(mode, args) }.exceptionOrNull()
    failure?.printStackTrace()
    exitProcess(if (failure == null) 0 else 1)
}

private fun exitCheck(mode: String, root: File) {
    val engine = loadedEngine()
    val files = kotlinFilesUnder(root).take(EXIT_CHECK_FILES)
    if (mode != "exit-syntax") {
        val session = engine.openSession(KotlinEngineSessionRequest(files.map { it.path }, emptyList(), System.getProperty("java.home")))
        files.forEach { session.referencesOf(it.path, KotlinReferenceDepth.Bodies) }
        if (mode == "exit-closed") session.close()
    } else {
        files.forEach { engine.readSyntax(it.path, it.readText()) }
    }
    if (mode == "exit-closed") engine.close()
    println("== $mode: main returns now; threads that are not daemons: ${Thread.getAllStackTraces().keys.filter { it.isAlive && !it.isDaemon }.map { it.name }.sorted()}")
}

private const val EXIT_CHECK_FILES: Int = 20

private fun measure(mode: String, args: Array<String>) {
    val root = File(args.getOrNull(1) ?: ".").canonicalFile
    val files = kotlinFilesUnder(root).let { all -> args.getOrNull(2)?.toIntOrNull()?.let(all::take) ?: all }
    fun pathOf(file: File): String = file.relativeTo(root).invariantSeparatorsPath
    val started = System.nanoTime()
    when (mode) {
        "konsist" -> {
            konsistFactsOf(files.first(), pathOf(files.first()))
            val first = millisSince(started)
            files.drop(1).forEach { konsistFactsOf(it, pathOf(it)) }
            val all = millisSince(started)
            val again = System.nanoTime()
            files.forEach { konsistFactsOf(it, pathOf(it)) }
            report(mode, files.size, listOf("first file: $first ms", "all files: $all ms", "all files again: ${millisSince(again)} ms"))
        }
        "engine-syntax" -> {
            val engine = loadedEngine()
            engineFactsOf(engine, files.first(), pathOf(files.first()))
            val first = millisSince(started)
            files.drop(1).forEach { engineFactsOf(engine, it, pathOf(it)) }
            val all = millisSince(started)
            val again = System.nanoTime()
            files.forEach { engineFactsOf(engine, it, pathOf(it)) }
            report(mode, files.size, listOf("first file: $first ms", "all files: $all ms", "all files again: ${millisSince(again)} ms", engine.description))
        }
        "engine-facts-resolved", "engine-signatures", "engine-bodies" -> {
            val engine = loadedEngine()
            val request = KotlinEngineSessionRequest(files.map { it.path }, emptyList(), System.getProperty("java.home"))
            val session = engine.openSession(request)
            val opened = millisSince(started)
            var found = 0
            var inProject = 0
            for (file in files) {
                when (mode) {
                    "engine-facts-resolved" -> if (session.factsOf(file.path) != null) found++
                    else -> session.referencesOf(file.path, if (mode == "engine-bodies") KotlinReferenceDepth.Bodies else KotlinReferenceDepth.Signatures)
                        .forEach { reference ->
                            found++
                            if (reference.targetFile != null) inProject++
                        }
                }
            }
            report(
                mode,
                files.size,
                listOf("session opened: $opened ms", "all files: ${millisSince(started)} ms", "answers: $found, into the project's own files: $inProject"),
            )
        }
        "parity" -> parity(root, files, ::pathOf)
        "edges" -> edges(files, ::pathOf)
        "generated" -> generatedParity(args.getOrNull(2)?.toIntOrNull() ?: GENERATED_FILES)
        else -> throw IllegalArgumentException("Unknown mode $mode.")
    }
}

private const val GENERATED_FILES: Int = 2000

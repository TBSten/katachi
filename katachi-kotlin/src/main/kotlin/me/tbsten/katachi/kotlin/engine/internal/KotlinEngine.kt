package me.tbsten.katachi.kotlin.engine.internal

import me.tbsten.katachi.InternalKatachiApi

/**
 * What `:katachi-kotlin` asks of the engine that reads Kotlin: what a file writes, and what its names resolve to.
 *
 * The implementation lives in `:katachi-kotlin-engine` and is loaded in a class loader of its
 * own, because the Analysis API it is built on cannot share a classpath with Konsist. Only this
 * package and the JDK are visible on both sides, so every signature here uses nothing else:
 * no `kotlin.*` type but those the JVM maps to its own (`String`, `Int`, `List`), and no default argument.
 *
 * ## Example 1: read one file without resolving anything
 * ```kt
 * val engine: KotlinEngine = KotlinEngineLoader.shared() ?: return
 * val facts = engine.readSyntax("src/main/kotlin/com/example/User.kt", "package com.example\n\nclass User")
 * facts.declarations.single().name // "User"
 * ```
 *
 * @see KotlinEngineSession
 */
@InternalKatachiApi
public interface KotlinEngine : AutoCloseable {
    /** What the engine is built on, for a report: `kotlin-analysis-api 2.5.0 (kotlin-stdlib 2.4.10)`. */
    public val description: String

    /**
     * What [text] writes, read as the Kotlin file [path]. Nothing is resolved, so no classpath is asked for.
     *
     * @param path how the answer names the file; it is not opened.
     */
    public fun readSyntax(path: String, text: String): KotlinFileFacts

    /** Opens the files of [request] as one module whose names can be resolved. Close it to free what it holds. */
    public fun openSession(request: KotlinEngineSessionRequest): KotlinEngineSession
}

/**
 * Kotlin files opened together, so that a name written in one resolves to its declaration in another.
 *
 * ## Example 1: list what a file refers to outside itself
 * ```kt
 * engine.openSession(KotlinEngineSessionRequest(sourceFiles, classpath = emptyList(), jdkHome = null)).use { session ->
 *     session.referencesOf(viewModelPath, KotlinReferenceDepth.Bodies)
 *         .mapNotNull { it.targetFile }
 * }
 * ```
 *
 * @see KotlinEngine.openSession
 */
@InternalKatachiApi
public interface KotlinEngineSession : AutoCloseable {
    /** The files the session reads, absolute and `/` separated: those of the request that exist. */
    public val files: List<String>

    /** What [absolutePath] writes, with each written type resolved where it can be; `null` for a file outside the session. */
    public fun factsOf(absolutePath: String): KotlinFileFacts?

    /**
     * What [absolutePath] refers to outside itself, in the order written; empty for a file outside the session.
     *
     * [KotlinReferenceDepth.Bodies] resolves every expression of the file, which costs what compiling its front end costs.
     */
    public fun referencesOf(absolutePath: String, depth: KotlinReferenceDepth): List<KotlinReferenceFacts>
}

/**
 * What a session is opened over.
 *
 * ## Example 1: a project's sources against its JDK only
 * ```kt
 * KotlinEngineSessionRequest(
 *     sourceFiles = listOf("/repo/src/main/kotlin/com/example/User.kt"),
 *     classpath = emptyList(),
 *     jdkHome = System.getProperty("java.home"),
 * )
 * ```
 *
 * @property sourceFiles the `.kt` files to read, absolute.
 * @property classpath the jars and class directories names may resolve into; a library left out leaves its names unresolved.
 * @property jdkHome the JDK whose classes names may resolve into, or `null` to resolve none.
 */
@InternalKatachiApi
public class KotlinEngineSessionRequest(
    public val sourceFiles: List<String>,
    public val classpath: List<String>,
    public val jdkHome: String?,
)

/**
 * How far into a file its references are followed.
 *
 * ## Example 1: only what the declarations promise
 * ```kt
 * session.referencesOf(path, KotlinReferenceDepth.Signatures)
 * ```
 */
@InternalKatachiApi
public enum class KotlinReferenceDepth {
    /** Imports and the types written in declarations: supertypes, parameters, return and property types, annotations. */
    Signatures,

    /** [Signatures], and every name in a body, an initializer or a default value. */
    Bodies,
}

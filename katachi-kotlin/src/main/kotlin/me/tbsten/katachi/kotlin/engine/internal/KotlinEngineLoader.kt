package me.tbsten.katachi.kotlin.engine.internal

import me.tbsten.katachi.InternalKatachiApi
import java.io.File
import java.net.URLClassLoader

/**
 * Loads the [KotlinEngine] from jars of its own, apart from the classpath of the caller.
 *
 * The engine's jars carry the same `org.jetbrains.kotlin.*` classes as the compiler Konsist
 * brings, and a newer `kotlin-stdlib` than a project on Kotlin 2.2 has. So they are never put on
 * the caller's classpath: the caller names them in the system property [CLASSPATH_PROPERTY] and
 * they are loaded in a class loader that sees the JDK and this package, and nothing else of the caller.
 *
 * ## Example 1: read a file with the engine the build configured
 * ```kt
 * // -Dkatachi.kotlin.engine.classpath=/.../katachi-kotlin-engine.jar:/.../kotlin-analysis-api-surface-2.5.0.jar:...
 * val engine = KotlinEngineLoader.shared() ?: return // the property is not set
 * engine.readSyntax("User.kt", "class User").declarations.single().name // "User"
 * ```
 *
 * @see KotlinEngine
 */
@InternalKatachiApi
public object KotlinEngineLoader {
    /** The system property naming the engine's jars and class directories, joined by the platform's path separator. */
    public const val CLASSPATH_PROPERTY: String = "katachi.kotlin.engine.classpath"

    /** The class [load] creates; it has to be on the classpath it is given and take no constructor argument. */
    public const val ENGINE_CLASS: String = "me.tbsten.katachi.kotlin.engine.analysisapi.internal.AnalysisApiKotlinEngine"

    private val sharedEngine: KotlinEngine? by lazy { configuredClasspath()?.let(::load) }

    /** The entries of [CLASSPATH_PROPERTY], or `null` when the property is not set or names nothing. */
    public fun configuredClasspath(): List<String>? =
        System.getProperty(CLASSPATH_PROPERTY)?.split(File.pathSeparator)?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }

    /**
     * The one engine of this JVM, loaded from [CLASSPATH_PROPERTY] on first use, or `null` when the property is not set.
     *
     * It is never closed: bringing the engine up costs more than a second, and every check of a run shares it. A JVM
     * that opened a session therefore keeps a thread of the engine, and does not end when its `main` returns (a test
     * worker is ended by its build tool).
     *
     * @throws KatachiKotlinEngineUnloadableException when the property names a classpath the engine cannot be created from.
     */
    public fun shared(): KotlinEngine? = sharedEngine

    /**
     * A new engine in a class loader of its own over [classpath]. Close it to free its parser and its class loader.
     *
     * @throws KatachiKotlinEngineUnloadableException when [classpath] holds no engine, or one that is not a [KotlinEngine] of this JVM.
     */
    public fun load(classpath: List<String>): KotlinEngine {
        val loader = EngineClassLoader(classpath, KotlinEngine::class.java.classLoader)
        val created = try {
            Class.forName(ENGINE_CLASS, true, loader).getDeclaredConstructor().newInstance()
        } catch (cause: ReflectiveOperationException) {
            loader.close()
            throw KatachiKotlinEngineUnloadableException(classpath = classpath, cause = cause)
        }
        val engine = created as? KotlinEngine ?: run {
            loader.close()
            throw KatachiKotlinEngineUnloadableException(classpath = classpath, cause = null)
        }
        return IsolatedEngine(engine, loader)
    }
}

// Parent first would hand the engine the caller's kotlin-stdlib and Konsist's compiler classes, so the parent is the
// platform loader and only this package is shared: its types are what the two sides pass each other.
private class EngineClassLoader(classpath: List<String>, private val api: ClassLoader) : URLClassLoader(
    "katachi-kotlin-engine",
    classpath.map { File(it).toURI().toURL() }.toTypedArray(),
    getPlatformClassLoader(),
) {
    override fun loadClass(name: String, resolve: Boolean): Class<*> =
        if (name.startsWith(SHARED_PACKAGE)) api.loadClass(name) else super.loadClass(name, resolve)
}

private const val SHARED_PACKAGE: String = "me.tbsten.katachi.kotlin.engine.internal."

// The platform under the engine looks its services up through the thread's context class loader.
private inline fun <T> ClassLoader.asContext(operation: String, block: () -> T): T {
    val thread = Thread.currentThread()
    val previous = thread.contextClassLoader
    thread.contextClassLoader = this
    try {
        return block()
    } catch (cause: RuntimeException) {
        throw KatachiKotlinEngineFailureException(operation = operation, cause = cause)
    } finally {
        thread.contextClassLoader = previous
    }
}

private class IsolatedEngine(private val engine: KotlinEngine, private val loader: URLClassLoader) : KotlinEngine {
    override val description: String get() = loader.asContext("describing itself") { engine.description }

    override fun readSyntax(path: String, text: String): KotlinFileFacts =
        loader.asContext("reading $path") { engine.readSyntax(path, text) }

    override fun openSession(request: KotlinEngineSessionRequest): KotlinEngineSession =
        IsolatedSession(loader.asContext("opening ${request.sourceFiles.size} files") { engine.openSession(request) }, loader)

    override fun close() {
        loader.asContext("closing") { engine.close() }
        loader.close()
    }
}

private class IsolatedSession(private val session: KotlinEngineSession, private val loader: ClassLoader) : KotlinEngineSession {
    override val files: List<String> get() = session.files

    override fun factsOf(absolutePath: String): KotlinFileFacts? =
        loader.asContext("reading $absolutePath") { session.factsOf(absolutePath) }

    override fun referencesOf(absolutePath: String, depth: KotlinReferenceDepth): List<KotlinReferenceFacts> =
        loader.asContext("resolving the names of $absolutePath") { session.referencesOf(absolutePath, depth) }

    override fun close(): Unit = loader.asContext("closing a session") { session.close() }
}

package me.tbsten.katachi.kotlin.engine.analysisapi.internal

import com.intellij.openapi.Disposable
import com.intellij.openapi.util.Disposer
import com.intellij.util.concurrency.AppExecutorUtil
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngine
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineSession
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineSessionRequest
import me.tbsten.katachi.kotlin.engine.internal.KotlinFileFacts
import org.jetbrains.kotlin.analysis.api.standalone.buildStandaloneAnalysisAPISession
import org.jetbrains.kotlin.platform.jvm.JvmPlatforms
import org.jetbrains.kotlin.psi.KtPsiFactory

/**
 * The [KotlinEngine] built on the Kotlin Analysis API in standalone mode.
 *
 * `:katachi-kotlin` creates it by name through a class loader of its own, so it has a
 * constructor that takes nothing. Every call is serialized: the prototype makes no claim about
 * analysing on several threads.
 *
 * ## Example 1: read a file's declarations without resolving anything
 * ```kt
 * AnalysisApiKotlinEngine().use { engine ->
 *     engine.readSyntax("User.kt", "class User(val id: Int)").declarations.single().name // "User"
 * }
 * ```
 */
@InternalKatachiApi
public class AnalysisApiKotlinEngine : KotlinEngine {
    private val disposable: Disposable = Disposer.newDisposable("katachi-kotlin-engine")

    // A session over no source still brings the parser up, which is all reading what a file writes asks for.
    private val factory: KtPsiFactory by lazy {
        val session = buildStandaloneAnalysisAPISession(disposable) {
            buildKtModuleProvider { platform = JvmPlatforms.defaultJvmPlatform }
        }
        KtPsiFactory(session.project, markGenerated = false)
    }

    override val description: String
        get() {
            val version = javaClass.classLoader.getResource("META-INF/compiler.version")?.readText()?.trim() ?: "unknown"
            return "kotlin-analysis-api $version (kotlin-stdlib ${KotlinVersion.CURRENT})"
        }

    override fun readSyntax(path: String, text: String): KotlinFileFacts = synchronized(ENGINE_LOCK) {
        val file = factory.createFile(path.substringAfterLast('/'), text.removePrefix(BYTE_ORDER_MARK))
        PsiFactsReader(path, file, ResolvedNames.NONE).read()
    }

    override fun openSession(request: KotlinEngineSessionRequest): KotlinEngineSession =
        synchronized(ENGINE_LOCK) { AnalysisApiSession(request) }

    override fun close(): Unit = synchronized(ENGINE_LOCK) {
        Disposer.dispose(disposable)
        // Once a session resolved a name the platform's pool keeps a thread that is not a daemon, and the JVM outlives `main`.
        AppExecutorUtil.shutdownApplicationScheduledExecutorService()
    }
}

internal val ENGINE_LOCK: Any = Any()

private const val BYTE_ORDER_MARK: String = "\uFEFF"

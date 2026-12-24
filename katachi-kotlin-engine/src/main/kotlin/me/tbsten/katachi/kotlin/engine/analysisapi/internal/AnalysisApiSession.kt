package me.tbsten.katachi.kotlin.engine.analysisapi.internal

import com.intellij.openapi.Disposable
import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import java.nio.file.Files
import java.nio.file.Path
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineSession
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineSessionRequest
import me.tbsten.katachi.kotlin.engine.internal.KotlinFileFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinReferenceDepth
import me.tbsten.katachi.kotlin.engine.internal.KotlinReferenceFacts
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.renderer.render
import org.jetbrains.kotlin.analysis.api.renderer.types.impl.KaTypeRendererForSource
import org.jetbrains.kotlin.analysis.api.resolution.symbols
import org.jetbrains.kotlin.analysis.api.resolution.tryResolveSymbols
import org.jetbrains.kotlin.analysis.api.session.analyze
import org.jetbrains.kotlin.analysis.api.standalone.buildStandaloneAnalysisAPISession
import org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaClassLikeSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaDefinitelyNotNullType
import org.jetbrains.kotlin.analysis.api.types.KaErrorType
import org.jetbrains.kotlin.analysis.api.types.KaFlexibleType
import org.jetbrains.kotlin.analysis.api.types.KaIntersectionType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.types.type
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtLibraryModule
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtSdkModule
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtSourceModule
import org.jetbrains.kotlin.platform.jvm.JvmPlatforms
import org.jetbrains.kotlin.psi.KtClassInitializer
import org.jetbrains.kotlin.psi.KtDeclarationWithBody
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtPackageDirective
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtPropertyDelegate
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtValueArgumentList
import org.jetbrains.kotlin.types.Variance

internal class AnalysisApiSession(request: KotlinEngineSessionRequest) : KotlinEngineSession {
    private val disposable: Disposable = Disposer.newDisposable("katachi-kotlin-engine session")

    private val filesByPath: Map<String, KtFile>

    init {
        val sources = request.sourceFiles.map(Path::of).filter(Files::isRegularFile)
        val binaries = (request.classpath.map(Path::of) + stdlibUnless(request.classpath)).filter(Files::exists)
        val session = buildStandaloneAnalysisAPISession(disposable) {
            buildKtModuleProvider {
                platform = JvmPlatforms.defaultJvmPlatform
                val jdk = request.jdkHome?.let { home ->
                    addModule(
                        buildKtSdkModule {
                            addBinaryRootsFromJdkHome(Path.of(home), isJre = true)
                            platform = JvmPlatforms.defaultJvmPlatform
                            libraryName = "jdk"
                        },
                    )
                }
                val libraries = binaries.takeIf { it.isNotEmpty() }?.let { roots ->
                    addModule(
                        buildKtLibraryModule {
                            addBinaryRoots(roots)
                            platform = JvmPlatforms.defaultJvmPlatform
                            libraryName = "classpath"
                        },
                    )
                }
                addModule(
                    buildKtSourceModule {
                        sources.forEach(::addSourceRoot)
                        listOfNotNull(jdk, libraries).forEach(::addRegularDependency)
                        platform = JvmPlatforms.defaultJvmPlatform
                        moduleName = "sources"
                    },
                )
            }
        }
        filesByPath = session.modulesWithFiles.values.flatten().filterIsInstance<KtFile>().associateBy { it.virtualFilePath }
    }

    override val files: List<String> = filesByPath.keys.toList()

    override fun factsOf(absolutePath: String): KotlinFileFacts? = synchronized(ENGINE_LOCK) {
        val file = filesByPath[normalized(absolutePath)] ?: return null
        analyze(file) {
            val names = ResolvedNames(
                ofType = { reference -> qualifiedNameOf(reference) },
                ofAnnotation = { entry -> entry.typeReference?.let { qualifiedNameOf(it) } },
            )
            PsiFactsReader(absolutePath, file, names).read()
        }
    }

    override fun referencesOf(absolutePath: String, depth: KotlinReferenceDepth): List<KotlinReferenceFacts> =
        synchronized(ENGINE_LOCK) {
            val file = filesByPath[normalized(absolutePath)] ?: return emptyList()
            val written = WrittenReferences(includeBodies = depth == KotlinReferenceDepth.Bodies).also { it.collect(file) }
            val lines = LineIndex(file.text)
            val seen = HashSet<String>()
            analyze(file) {
                buildList {
                    for ((reference, inSignature) in written.found) {
                        val line = lines.lineOf(reference.textRange.startOffset)
                        // The candidates of a call that does not resolve count too: with no library on the classpath an argument's type can be unknown.
                        for (symbol in reference.tryResolveSymbols()?.symbols.orEmpty()) {
                            val name = qualifiedNameOf(symbol) ?: continue
                            val declaredIn = symbol.psi?.containingFile?.virtualFile?.path?.takeIf { it in filesByPath }
                            if (declaredIn == file.virtualFilePath) continue
                            if (seen.add("$line $name $declaredIn")) {
                                add(KotlinReferenceFacts(line, reference.text, name, declaredIn, inSignature))
                            }
                        }
                    }
                }
            }
        }

    override fun close(): Unit = synchronized(ENGINE_LOCK) { Disposer.dispose(disposable) }
}

// Resolving against no kotlin-stdlib leaves `String` itself unresolved, so the engine's own stands in when the caller names none.
private fun stdlibUnless(classpath: List<String>): List<Path> {
    if (classpath.any { it.substringAfterLast('/').startsWith("kotlin-stdlib") }) return emptyList()
    val own = Unit::class.java.protectionDomain?.codeSource?.location ?: return emptyList()
    return listOf(Path.of(own.toURI()))
}

private fun normalized(path: String): String = Path.of(path).toAbsolutePath().normalize().toString().replace('\\', '/')

context(session: KaSession)
private fun qualifiedNameOf(reference: KtTypeReference): String? {
    val type = reference.type
    return if (type.hasError()) null else type.render(KaTypeRendererForSource.WITH_QUALIFIED_NAMES, Variance.INVARIANT)
}

private fun KaType.hasError(): Boolean = when (this) {
    is KaErrorType -> true
    is KaClassType -> typeArguments.any { it.type?.hasError() == true }
    is KaDefinitelyNotNullType -> original.hasError()
    is KaFlexibleType -> lowerBound.hasError() || upperBound.hasError()
    is KaIntersectionType -> conjuncts.any { it.hasError() }
    else -> false
}

// A member counts for its class, so that a rule about files is asked about the file declaring the class.
private fun qualifiedNameOf(symbol: KaSymbol): String? = when (symbol) {
    is KaClassLikeSymbol -> symbol.classId?.asSingleFqName()?.asString()
    is KaConstructorSymbol -> symbol.containingClassId?.asSingleFqName()?.asString()
    is KaCallableSymbol -> symbol.callableId?.let { id -> (id.classId?.asSingleFqName() ?: id.asSingleFqName()).asString() }
    else -> null
}

private class WrittenReferences(private val includeBodies: Boolean) {
    val found: MutableList<Pair<KtNameReferenceExpression, Boolean>> = ArrayList()

    fun collect(element: PsiElement, inBody: Boolean = false) {
        if (element is KtNameReferenceExpression) {
            found += element to !inBody
            return
        }
        for (child in element.children) {
            if (child is PsiComment || child is KtPackageDirective) continue
            val childInBody = inBody || isBody(element, child)
            if (childInBody && !includeBodies) continue
            collect(child, childInBody)
        }
    }

    private fun isBody(parent: PsiElement, child: PsiElement): Boolean = when {
        child is KtValueArgumentList || child is KtPropertyDelegate || child is KtPropertyAccessor -> true
        parent is KtClassInitializer -> true
        parent is KtDeclarationWithBody -> child == parent.bodyExpression
        parent is KtProperty -> child == parent.initializer
        parent is KtParameter -> child == parent.defaultValue
        else -> false
    }
}

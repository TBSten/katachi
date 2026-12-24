package me.tbsten.katachi.kotlin.engine.analysisapi.internal

import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import me.tbsten.katachi.kotlin.engine.internal.KotlinBodyKind
import me.tbsten.katachi.kotlin.engine.internal.KotlinConstructorFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinDeclarationFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinDeclarationKind
import me.tbsten.katachi.kotlin.engine.internal.KotlinFileFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinImportFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinParameterFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinPropertyFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinTypeFacts
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassInitializer
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtSecondaryConstructor
import org.jetbrains.kotlin.psi.KtTypeAlias

internal class PsiFactsReader(
    private val path: String,
    private val file: KtFile,
    private val names: ResolvedNames,
) {
    private val parts = PsiSignatureReader(names, LineIndex(file.text))

    fun read(): KotlinFileFacts {
        val packageName = file.packageFqName.asString().takeIf { it.isNotEmpty() }
        return KotlinFileFacts(
            path,
            packageName,
            file.packageDirective?.takeIf { packageName != null }?.let(parts::lineOf),
            file.importDirectives.map { import ->
                KotlinImportFacts(
                    import.importedFqName?.asString().orEmpty(),
                    import.aliasName,
                    import.isAllUnder,
                    parts.lineOf(import),
                )
            },
            file.fileAnnotationList?.annotationEntries.orEmpty().map(parts::annotationOf),
            file.declarations.mapNotNull(::declarationOf),
            PsiTreeUtil.collectElementsOfType(file, PsiErrorElement::class.java).size,
        )
    }

    private fun declarationOf(declaration: KtDeclaration): KotlinDeclarationFacts? = when (declaration) {
        // An enum entry is a KtClass too, so it is asked first.
        is KtEnumEntry -> factsOf(declaration, KotlinDeclarationKind.EnumEntry)
        is KtClass -> typeOf(declaration, if (declaration.isInterface()) KotlinDeclarationKind.Interface else KotlinDeclarationKind.Class)
        is KtObjectDeclaration -> typeOf(declaration, KotlinDeclarationKind.Object)
        is KtNamedFunction -> factsOf(
            declaration,
            KotlinDeclarationKind.Function,
            receiverType = declaration.receiverTypeReference?.let(parts::typeOf),
            type = declaration.typeReference?.let(parts::typeOf),
            parameters = declaration.valueParameters.map(parts::parameterOf),
            body = when {
                !declaration.hasBody() -> KotlinBodyKind.None
                declaration.hasBlockBody() -> KotlinBodyKind.Block
                else -> KotlinBodyKind.Expression
            },
        )
        is KtProperty -> factsOf(
            declaration,
            if (declaration.isVar) KotlinDeclarationKind.Var else KotlinDeclarationKind.Val,
            receiverType = declaration.receiverTypeReference?.let(parts::typeOf),
            type = declaration.typeReference?.let(parts::typeOf),
            property = KotlinPropertyFacts(
                declaration.getter != null,
                declaration.setter != null,
                declaration.setter?.let(parts::modifiersOf).orEmpty(),
                declaration.delegateExpression?.text,
                declaration.fieldDeclaration != null,
                declaration.fieldDeclaration?.typeReference?.let(parts::typeOf),
            ),
        )
        is KtTypeAlias -> factsOf(declaration, KotlinDeclarationKind.TypeAlias, type = declaration.getTypeReference()?.let(parts::typeOf))
        is KtSecondaryConstructor -> factsOf(
            declaration,
            KotlinDeclarationKind.Constructor,
            name = CONSTRUCTOR,
            parameters = declaration.valueParameters.map(parts::parameterOf),
        )
        is KtClassInitializer -> factsOf(declaration, KotlinDeclarationKind.Init, name = INIT)
        else -> null
    }

    private fun typeOf(declaration: KtClassOrObject, kind: KotlinDeclarationKind): KotlinDeclarationFacts {
        val written = declaration.primaryConstructor
        val constructor = (declaration as? KtClass)?.takeIf { kind == KotlinDeclarationKind.Class }?.let {
            KotlinConstructorFacts(
                written != null,
                written?.let(parts::modifiersOf).orEmpty(),
                written?.annotationEntries.orEmpty().map(parts::annotationOf),
                written?.valueParameters.orEmpty().map(parts::parameterOf),
            )
        }
        // The properties a primary constructor declares come first, which is the order Konsist lists them in.
        val constructorProperties = if (declaration is KtClass) {
            declaration.primaryConstructorParameters.filter { it.hasValOrVar() }.map(::constructorPropertyOf)
        } else {
            emptyList()
        }
        return factsOf(
            declaration,
            kind,
            supertypes = declaration.superTypeListEntries.mapNotNull { it.typeReference }.map(parts::typeOf),
            primaryConstructor = constructor,
            members = constructorProperties + declaration.declarations.mapNotNull(::declarationOf),
        )
    }

    private fun constructorPropertyOf(parameter: KtParameter): KotlinDeclarationFacts = factsOf(
        parameter,
        if (parameter.isMutable) KotlinDeclarationKind.Var else KotlinDeclarationKind.Val,
        type = parameter.typeReference?.let(parts::typeOf),
        property = KotlinPropertyFacts(false, false, emptyList(), null, false, null),
        inPrimaryConstructor = true,
    )

    private fun factsOf(
        declaration: KtDeclaration,
        kind: KotlinDeclarationKind,
        name: String = declaration.name.orEmpty(),
        receiverType: KotlinTypeFacts? = null,
        type: KotlinTypeFacts? = null,
        supertypes: List<KotlinTypeFacts> = emptyList(),
        parameters: List<KotlinParameterFacts>? = null,
        body: KotlinBodyKind? = null,
        property: KotlinPropertyFacts? = null,
        primaryConstructor: KotlinConstructorFacts? = null,
        inPrimaryConstructor: Boolean = false,
        members: List<KotlinDeclarationFacts>? = null,
    ): KotlinDeclarationFacts = KotlinDeclarationFacts(
        kind,
        name,
        parts.headLineOf(declaration),
        parts.modifiersOf(declaration),
        parts.annotationsOf(declaration),
        declaration.docComment != null,
        parts.contextParametersOf(declaration),
        parts.typeParametersOf(declaration),
        receiverType,
        type,
        supertypes,
        parameters,
        body,
        property,
        primaryConstructor,
        inPrimaryConstructor,
        members,
    )
}

private const val CONSTRUCTOR: String = "constructor"

private const val INIT: String = "init"

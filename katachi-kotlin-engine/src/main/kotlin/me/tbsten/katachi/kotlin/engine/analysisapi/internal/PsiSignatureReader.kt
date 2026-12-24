package me.tbsten.katachi.kotlin.engine.analysisapi.internal

import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiWhiteSpace
import me.tbsten.katachi.kotlin.engine.internal.KotlinAnnotationFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinParameterFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinTypeFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinTypeParameterFacts
import org.jetbrains.kotlin.lexer.KtModifierKeywordToken
import org.jetbrains.kotlin.psi.KtAnnotated
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtModifierListOwner
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtTypeParameterListOwner
import org.jetbrains.kotlin.psi.KtTypeReference

internal class ResolvedNames(
    val ofType: (KtTypeReference) -> String?,
    val ofAnnotation: (KtAnnotationEntry) -> String?,
) {
    companion object {
        val NONE: ResolvedNames = ResolvedNames(ofType = { null }, ofAnnotation = { null })
    }
}

internal class PsiSignatureReader(private val names: ResolvedNames, private val lines: LineIndex) {
    fun lineOf(element: PsiElement): Int = lines.lineOf(element.textRange.startOffset)

    // A KDoc and the comments bound to a declaration are its first children, while a report means its first annotation, modifier or keyword.
    fun headLineOf(declaration: PsiElement): Int {
        var child = declaration.firstChild
        while (child is PsiComment || child is PsiWhiteSpace) child = child.nextSibling
        return lineOf(child ?: declaration)
    }

    fun typeOf(reference: KtTypeReference): KotlinTypeFacts = KotlinTypeFacts(reference.text, names.ofType(reference))

    fun annotationOf(entry: KtAnnotationEntry): KotlinAnnotationFacts =
        KotlinAnnotationFacts(entry.text, lineOf(entry), names.ofAnnotation(entry))

    fun annotationsOf(declaration: KtDeclaration): List<KotlinAnnotationFacts> =
        (declaration as? KtAnnotated)?.annotationEntries.orEmpty().map(::annotationOf)

    fun modifiersOf(owner: KtModifierListOwner): List<String> =
        owner.modifierList?.node?.getChildren(null).orEmpty()
            .filter { it.elementType is KtModifierKeywordToken }
            .map { it.text }

    fun parameterOf(parameter: KtParameter): KotlinParameterFacts = KotlinParameterFacts(
        parameter.name ?: UNNAMED,
        parameter.typeReference?.let(::typeOf),
        parameter.valOrVarKeyword?.text,
        modifiersOf(parameter),
        parameter.defaultValue?.text,
    )

    fun contextParametersOf(declaration: KtDeclaration): List<KotlinParameterFacts> {
        val list = declaration.modifierList?.contextParameterList ?: return emptyList()
        val receivers = list.contextReceivers().map { receiver ->
            KotlinParameterFacts(UNNAMED, receiver.typeReference()?.let(::typeOf), null, emptyList(), null)
        }
        return list.contextParameters.map(::parameterOf) + receivers
    }

    fun typeParametersOf(declaration: KtDeclaration): List<KotlinTypeParameterFacts> {
        val owner = declaration as? KtTypeParameterListOwner ?: return emptyList()
        return owner.typeParameters.map { parameter ->
            val name = parameter.name.orEmpty()
            val constrained = owner.typeConstraints
                .filter { it.subjectTypeParameterName?.getReferencedName() == name }
                .mapNotNull { it.boundTypeReference }
            KotlinTypeParameterFacts(
                name,
                modifiersOf(parameter),
                (listOfNotNull(parameter.extendsBound) + constrained).map(::typeOf),
            )
        }
    }
}

private const val UNNAMED: String = "_"

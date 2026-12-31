package me.tbsten.katachi.konsist.declarations.internal

import com.lemonappdev.konsist.api.declaration.KoBaseDeclaration
import com.lemonappdev.konsist.api.declaration.KoClassDeclaration
import com.lemonappdev.konsist.api.declaration.KoEnumConstantDeclaration
import com.lemonappdev.konsist.api.declaration.KoFunctionDeclaration
import com.lemonappdev.konsist.api.declaration.KoInitBlockDeclaration
import com.lemonappdev.konsist.api.declaration.KoInterfaceDeclaration
import com.lemonappdev.konsist.api.declaration.KoObjectDeclaration
import com.lemonappdev.konsist.api.declaration.KoPropertyDeclaration
import com.lemonappdev.konsist.api.declaration.KoSecondaryConstructorDeclaration
import com.lemonappdev.konsist.api.declaration.KoTypeAliasDeclaration
import com.lemonappdev.konsist.api.provider.KoAnnotationProvider
import com.lemonappdev.konsist.api.provider.KoDeclarationProvider
import com.lemonappdev.konsist.api.provider.KoIsConstructorDefinedProvider
import com.lemonappdev.konsist.api.provider.KoKDocProvider
import com.lemonappdev.konsist.api.provider.KoNameProvider
import com.lemonappdev.konsist.api.provider.KoTextProvider
import com.lemonappdev.konsist.api.provider.KoTypeParameterProvider
import com.lemonappdev.konsist.api.provider.modifier.KoModifierProvider

// Every query with an `includeNested` is asked with `false`: Konsist's default is `true`, which lists a nested class's members as the file's own.

private val MODIFIERS_BY_KEYWORD: Map<String, ModifierName> = ModifierName.entries.associateBy { it.keyword }

private const val UNIT: String = "Unit"

internal class FactReader(
    private val packageName: String?,
    private val imports: List<ImportedName>,
) {
    fun declarationsOf(container: KoDeclarationProvider): List<DeclarationFact> =
        container.declarations(includeNested = false, includeLocal = false).mapNotNull(::factOf)

    private fun factOf(declaration: KoBaseDeclaration): DeclarationFact? = when (declaration) {
        is KoClassDeclaration -> typeFact(declaration, DeclarationKindName.Class)
        is KoInterfaceDeclaration -> typeFact(declaration, DeclarationKindName.Interface)
        is KoObjectDeclaration -> typeFact(declaration, DeclarationKindName.Object)
        is KoFunctionDeclaration -> functionFact(declaration)
        is KoPropertyDeclaration -> propertyFact(declaration)
        is KoTypeAliasDeclaration -> fact(declaration, DeclarationKindName.TypeAlias, propertyType = typeTextOf(declaration.type.text))
        is KoEnumConstantDeclaration -> fact(declaration, DeclarationKindName.EnumEntry)
        is KoSecondaryConstructorDeclaration -> fact(
            declaration,
            DeclarationKindName.Constructor,
            parameters = declaration.parameters.map(::parameterFactOf),
            name = DeclarationKindName.Constructor.keyword,
        )
        is KoInitBlockDeclaration -> fact(declaration, DeclarationKindName.Init, name = DeclarationKindName.Init.keyword)
        else -> null
    }

    private fun typeFact(declaration: KoBaseDeclaration, kind: DeclarationKindName): DeclarationFact {
        val name = nameOf(declaration)
        val text = (declaration as? KoTextProvider)?.text.orEmpty()
        val constructor = (declaration as? KoClassDeclaration)?.let { type ->
            type.primaryConstructor?.let { written ->
                ConstructorFact(modifiersOf(written), written.parameters.map(::parameterFactOf))
            } ?: ConstructorFact(emptySet(), emptyList())
        }
        return fact(
            declaration = declaration,
            kind = kind,
            supertypes = supertypesOf(headerTextOf(text, annotationTextsOf(declaration)), name),
            members = (declaration as? KoDeclarationProvider)?.let(::declarationsOf).orEmpty(),
            details = detailsOf(declaration, primaryConstructor = constructor),
        )
    }

    private fun functionFact(declaration: KoFunctionDeclaration): DeclarationFact {
        val written = declaration.returnType?.text
        val returnType = when {
            written != null -> typeTextOf(written)
            declaration.hasExpressionBody -> null
            else -> typeTextOf(UNIT)
        }
        return fact(
            declaration = declaration,
            kind = DeclarationKindName.Function,
            receiver = declaration.receiverType?.text,
            parameters = declaration.parameters.map(::parameterFactOf),
            returnType = returnType,
            returnTypeWritten = written != null,
            details = detailsOf(
                declaration,
                contextParameters = contextParametersOf(declaration),
                body = when {
                    declaration.hasExpressionBody -> BodyKind.Expression
                    declaration.hasBlockBody -> BodyKind.Block
                    else -> BodyKind.None
                },
            ),
        )
    }

    private fun propertyFact(declaration: KoPropertyDeclaration): DeclarationFact {
        val backingField = declaration.explicitBackingField
        val property = PropertyDetailFacts(
            hasGetter = declaration.hasGetter,
            hasSetter = declaration.hasSetter,
            setterModifiers = declaration.setter?.let(::modifiersOf).orEmpty(),
            delegate = declaration.delegateName,
            hasBackingField = backingField != null,
            backingFieldType = backingField?.type?.text?.let(::typeTextOf),
        )
        return fact(
            declaration = declaration,
            kind = if (declaration.isVar) DeclarationKindName.Var else DeclarationKindName.Val,
            receiver = declaration.receiverType?.text,
            propertyType = declaration.type?.text?.let(::typeTextOf),
            details = detailsOf(
                declaration,
                contextParameters = contextParametersOf(declaration),
                property = property,
            ),
        )
    }

    private fun fact(
        declaration: KoBaseDeclaration,
        kind: DeclarationKindName,
        receiver: String? = null,
        supertypes: List<SupertypeFact> = emptyList(),
        propertyType: TypeText? = null,
        parameters: List<ParameterFact>? = null,
        returnType: TypeText? = null,
        returnTypeWritten: Boolean = false,
        members: List<DeclarationFact>? = null,
        name: String = nameOf(declaration),
        details: DetailFacts = detailsOf(declaration),
    ): DeclarationFact {
        val line = lineOfElement(declaration)
        return DeclarationFact(
            kind = kind,
            name = name,
            receiver = receiver?.let { typeTextOf(withoutOuterParentheses(it.trim())) },
            modifiers = modifiersOf(declaration),
            annotations = annotationTextsOf(declaration).map { annotationFactOf(it, packageName, imports) },
            supertypes = supertypes,
            propertyType = propertyType,
            parameters = parameters,
            returnType = returnType,
            returnTypeWritten = returnTypeWritten,
            line = line?.plus(kDocLinesOf(declaration)),
            members = members,
            inConstructor = (declaration as? KoIsConstructorDefinedProvider)?.isConstructorDefined == true,
            details = details,
        )
    }

    private fun detailsOf(
        declaration: KoBaseDeclaration,
        contextParameters: List<ParameterFact> = emptyList(),
        body: BodyKind? = null,
        property: PropertyDetailFacts? = null,
        primaryConstructor: ConstructorFact? = null,
    ): DetailFacts = DetailFacts(
        contextParameters = contextParameters,
        typeParameters = (declaration as? KoTypeParameterProvider)?.typeParameters.orEmpty().map { parameter ->
            TypeParameterFact(
                name = parameter.name,
                modifiers = parameter.modifiers.map { it.type }.filterTo(LinkedHashSet()) { it in TYPE_PARAMETER_WORDS },
                bounds = parameter.upperBounds.map { typeTextOf(it.text) },
            )
        },
        hasKDoc = (declaration as? KoKDocProvider)?.hasKDoc == true,
        body = body,
        property = property,
        primaryConstructor = primaryConstructor,
    )
}

private val TYPE_PARAMETER_WORDS: Set<String> = setOf("reified", "in", "out")

private fun modifiersOf(declaration: Any): Set<ModifierName> =
    (declaration as? KoModifierProvider)?.modifiers.orEmpty().mapNotNullTo(LinkedHashSet()) { MODIFIERS_BY_KEYWORD[it.type] }

private fun annotationTextsOf(declaration: KoBaseDeclaration): List<String> =
    (declaration as? KoAnnotationProvider)?.annotations.orEmpty().map { it.text }

private fun nameOf(declaration: KoBaseDeclaration): String =
    (declaration as? KoNameProvider)?.name.orEmpty().removeSurrounding("`")

// Konsist places a declaration where its text starts (its KDoc), while a report means the line of its first annotation, modifier or keyword.
private fun kDocLinesOf(declaration: KoBaseDeclaration): Int {
    val text = (declaration as? KoTextProvider)?.text ?: return 0
    val rest = withoutLeadingComments(text)
    return text.substring(0, text.length - rest.length).count { it == '\n' }
}

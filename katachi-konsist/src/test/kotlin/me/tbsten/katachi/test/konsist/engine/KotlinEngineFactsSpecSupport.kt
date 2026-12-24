@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.konsist.engine

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.AnnotationFact
import me.tbsten.katachi.konsist.declarations.internal.BodyKind
import me.tbsten.katachi.konsist.declarations.internal.ConstructorFact
import me.tbsten.katachi.konsist.declarations.internal.DeclarationFact
import me.tbsten.katachi.konsist.declarations.internal.DeclarationKindName
import me.tbsten.katachi.konsist.declarations.internal.DetailFacts
import me.tbsten.katachi.konsist.declarations.internal.FileAnnotationFact
import me.tbsten.katachi.konsist.declarations.internal.ImportFact
import me.tbsten.katachi.konsist.declarations.internal.ImportedName
import me.tbsten.katachi.konsist.declarations.internal.KtFileFacts
import me.tbsten.katachi.konsist.declarations.internal.ModifierName
import me.tbsten.katachi.konsist.declarations.internal.ParameterFact
import me.tbsten.katachi.konsist.declarations.internal.PropertyDetailFacts
import me.tbsten.katachi.konsist.declarations.internal.SupertypeFact
import me.tbsten.katachi.konsist.declarations.internal.TypeParameterFact
import me.tbsten.katachi.konsist.declarations.internal.TypeText
import me.tbsten.katachi.konsist.declarations.internal.annotationFactOf
import me.tbsten.katachi.konsist.declarations.internal.canonicalType
import me.tbsten.katachi.konsist.declarations.internal.collapseSpaces
import me.tbsten.katachi.konsist.declarations.internal.typeTextOf
import me.tbsten.katachi.konsist.declarations.internal.withoutOuterParentheses
import me.tbsten.katachi.konsist.declarations.internal.withoutTypeArguments
import me.tbsten.katachi.kotlin.engine.internal.KotlinAnnotationFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinBodyKind
import me.tbsten.katachi.kotlin.engine.internal.KotlinDeclarationFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinDeclarationKind
import me.tbsten.katachi.kotlin.engine.internal.KotlinFileFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinParameterFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinTypeFacts

private val MODIFIERS_BY_KEYWORD: Map<String, ModifierName> = ModifierName.entries.associateBy { it.keyword }

private val PARAMETER_MODIFIERS: Set<String> = setOf("vararg", "noinline", "crossinline")

private val TYPE_PARAMETER_MODIFIERS: Set<String> = setOf("reified", "in", "out")

// Where the Konsist reading works a fact out of a declaration's text (supertypes, context parameters, a backing field),
// this keeps the engine's own answer: mirroring those rules here would hide the differences the comparison is for.
internal fun KotlinFileFacts.asKtFileFacts(): KtFileFacts {
    val imported = imports.map { ImportedName(path = it.path, alias = it.alias, isWildcard = it.isWildcard) }
    val reader = EngineFacts(packageName, imported)
    return KtFileFacts(
        path = path,
        packageName = packageName,
        packageLine = packageLine,
        imports = imports.map { ImportFact(path = if (it.isWildcard) "${it.path}.*" else it.path, line = it.line) },
        declarations = declarations.map(reader::factOf),
        fileAnnotations = fileAnnotations.map {
            FileAnnotationFact(annotationFactOf(it.text, packageName, imported), collapseSpaces(it.text), it.line)
        },
    )
}

private class EngineFacts(private val packageName: String?, private val imports: List<ImportedName>) {
    fun factOf(declaration: KotlinDeclarationFacts): DeclarationFact {
        val isFunction = declaration.kind == KotlinDeclarationKind.Function
        val hasPropertyType = declaration.kind in setOf(KotlinDeclarationKind.Val, KotlinDeclarationKind.Var, KotlinDeclarationKind.TypeAlias)
        return DeclarationFact(
            kind = kindOf(declaration.kind),
            name = declaration.name,
            receiver = declaration.receiverType?.let { typeTextOf(withoutOuterParentheses(it.text.trim())) },
            modifiers = modifiersOf(declaration.modifiers),
            annotations = declaration.annotations.map(::annotationOf),
            supertypes = declaration.supertypes.map { supertype ->
                val single = collapseSpaces(supertype.text)
                SupertypeFact(single, canonicalType(withoutTypeArguments(single)), canonicalType(single))
            },
            propertyType = declaration.type?.takeIf { hasPropertyType }?.let(::typeOf),
            parameters = declaration.parameters?.map(::parameterOf),
            returnType = when {
                !isFunction -> null
                declaration.type != null -> declaration.type?.let(::typeOf)
                declaration.body == KotlinBodyKind.Expression -> null
                else -> typeTextOf("Unit")
            },
            returnTypeWritten = isFunction && declaration.type != null,
            line = declaration.line,
            members = declaration.members?.map(::factOf),
            inConstructor = declaration.inPrimaryConstructor,
            details = DetailFacts(
                contextParameters = declaration.contextParameters.map { ParameterFact(it.name, typeOf(it.type)) },
                typeParameters = declaration.typeParameters.map { parameter ->
                    TypeParameterFact(
                        name = parameter.name,
                        modifiers = parameter.modifiers.filterTo(LinkedHashSet()) { it in TYPE_PARAMETER_MODIFIERS },
                        bounds = parameter.bounds.map(::typeOf),
                    )
                },
                hasKDoc = declaration.hasKDoc,
                body = declaration.body?.let(::bodyOf),
                property = declaration.property?.let { property ->
                    PropertyDetailFacts(
                        hasGetter = property.hasGetter,
                        hasSetter = property.hasSetter,
                        setterModifiers = modifiersOf(property.setterModifiers),
                        // The name Konsist gives a delegate: what is written after `by`, up to its lambda.
                        delegate = property.delegate?.replace("\n", " ")?.substringBefore("{")?.removeSuffix(" "),
                        hasBackingField = property.hasBackingField,
                        backingFieldType = property.backingFieldType?.let(::typeOf),
                    )
                },
                primaryConstructor = declaration.primaryConstructor?.let { constructor ->
                    ConstructorFact(modifiersOf(constructor.modifiers), constructor.parameters.map(::parameterOf))
                },
            ),
        )
    }

    private fun annotationOf(annotation: KotlinAnnotationFacts): AnnotationFact = annotationFactOf(annotation.text, packageName, imports)

    private fun parameterOf(parameter: KotlinParameterFacts): ParameterFact = ParameterFact(
        name = parameter.name,
        type = typeOf(parameter.type),
        modifiers = (listOfNotNull(parameter.valOrVar) + parameter.modifiers.filter { it in PARAMETER_MODIFIERS }).toSet(),
        defaultValue = parameter.defaultValue?.let(::collapseSpaces),
    )

    private fun typeOf(type: KotlinTypeFacts?): TypeText = typeTextOf(type?.text.orEmpty())

    private fun modifiersOf(keywords: List<String>): Set<ModifierName> = keywords.mapNotNullTo(LinkedHashSet()) { MODIFIERS_BY_KEYWORD[it] }

    private fun kindOf(kind: KotlinDeclarationKind): DeclarationKindName = when (kind) {
        KotlinDeclarationKind.Class -> DeclarationKindName.Class
        KotlinDeclarationKind.Interface -> DeclarationKindName.Interface
        KotlinDeclarationKind.Object -> DeclarationKindName.Object
        KotlinDeclarationKind.Function -> DeclarationKindName.Function
        KotlinDeclarationKind.Val -> DeclarationKindName.Val
        KotlinDeclarationKind.Var -> DeclarationKindName.Var
        KotlinDeclarationKind.TypeAlias -> DeclarationKindName.TypeAlias
        KotlinDeclarationKind.EnumEntry -> DeclarationKindName.EnumEntry
        KotlinDeclarationKind.Constructor -> DeclarationKindName.Constructor
        KotlinDeclarationKind.Init -> DeclarationKindName.Init
    }

    private fun bodyOf(body: KotlinBodyKind): BodyKind = when (body) {
        KotlinBodyKind.Expression -> BodyKind.Expression
        KotlinBodyKind.Block -> BodyKind.Block
        KotlinBodyKind.None -> BodyKind.None
    }
}

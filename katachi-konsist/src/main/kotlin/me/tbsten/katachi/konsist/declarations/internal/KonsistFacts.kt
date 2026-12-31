package me.tbsten.katachi.konsist.declarations.internal

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.declaration.KoParameterDeclaration
import com.lemonappdev.konsist.api.provider.KoBaseProvider
import com.lemonappdev.konsist.api.provider.KoPathProvider
import me.tbsten.katachi.konsist.internal.lineOf

internal fun ktFileFactsOf(file: KoFileDeclaration, path: String): KtFileFacts {
    val packageName = file.packagee?.name?.takeIf { it.isNotEmpty() }
    val imports = file.imports.map { import ->
        ImportedName(path = import.name.removeSuffix(".*"), alias = import.alias?.name, isWildcard = import.isWildcard)
    }
    val reader = FactReader(packageName, imports)
    return KtFileFacts(
        path = path,
        packageName = packageName,
        packageLine = file.packagee?.let(::lineOfElement),
        imports = file.imports.zip(imports).map { (import, imported) ->
            ImportFact(path = if (imported.isWildcard) "${imported.path}.*" else imported.path, line = lineOfElement(import))
        },
        declarations = reader.declarationsOf(file),
        fileAnnotations = file.annotations.map { annotation ->
            FileAnnotationFact(annotationFactOf(annotation.text, packageName, imports), collapseSpaces(annotation.text), lineOfElement(annotation))
        },
    )
}

internal fun parameterFactOf(parameter: KoParameterDeclaration): ParameterFact = ParameterFact(
    name = parameter.name.removeSurrounding("`"),
    type = typeTextOf(parameter.type.text),
    modifiers = buildSet {
        if (parameter.isVal) add("val")
        if (parameter.isVar) add("var")
        if (parameter.hasVarArgModifier) add("vararg")
        if (parameter.hasNoInlineModifier) add("noinline")
        if (parameter.hasCrossInlineModifier) add("crossinline")
    },
    defaultValue = parameter.defaultValue?.let(::collapseSpaces),
)

internal fun typeTextOf(text: String): TypeText = TypeText(collapseSpaces(text), canonicalType(text))

internal fun lineOfElement(element: KoBaseProvider): Int? {
    val path = (element as? KoPathProvider)?.path ?: return null
    return lineOf(element, path)
}

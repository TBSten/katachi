package me.tbsten.katachi.konsist.declarations.internal

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.declaration.KoParameterDeclaration
import com.lemonappdev.konsist.api.provider.KoBaseProvider
import com.lemonappdev.konsist.api.provider.KoPathProvider
import com.lemonappdev.konsist.core.util.KotlinFileParser
import java.io.File
import java.nio.file.Files
import me.tbsten.katachi.konsist.internal.lineOf

// A file with a byte order mark is read again without it: Konsist reads no package or import from one, which would let a prohibited import through unseen.
internal fun ktFileFactsOf(parsed: KoFileDeclaration, path: String): KtFileFacts {
    val file = if (parsed.text.startsWith(BYTE_ORDER_MARK)) withoutByteOrderMark(parsed) else parsed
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

private const val BYTE_ORDER_MARK: Char = '\uFEFF'

// Parsed from a copy in a directory of its own; lines do not move, as the mark is on the first one.
private fun withoutByteOrderMark(file: KoFileDeclaration): KoFileDeclaration {
    val directory = Files.createTempDirectory("katachi-bom").toFile()
    try {
        val copy = File(directory, File(file.path).name)
        copy.writeText(file.text.removePrefix(BYTE_ORDER_MARK.toString()))
        return KotlinFileParser.getKoFile(copy)
    } finally {
        directory.deleteRecursively()
    }
}

internal fun typeTextOf(text: String): TypeText = TypeText(collapseSpaces(text), canonicalType(text))

internal fun lineOfElement(element: KoBaseProvider): Int? {
    val path = (element as? KoPathProvider)?.path ?: return null
    return lineOf(element, path)
}

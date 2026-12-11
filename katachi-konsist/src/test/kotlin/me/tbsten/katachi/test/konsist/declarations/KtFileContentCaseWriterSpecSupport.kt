package me.tbsten.katachi.test.konsist.declarations

import me.tbsten.katachi.konsist.declarations.ClassBodyScope
import me.tbsten.katachi.konsist.declarations.DeclarationAllow
import me.tbsten.katachi.konsist.declarations.DeclarationListScope
import me.tbsten.katachi.konsist.declarations.DeclarationVocabulary
import me.tbsten.katachi.konsist.declarations.KtFileContentScope
import me.tbsten.katachi.konsist.declarations.Modifiers
import me.tbsten.katachi.konsist.declarations.PropertyKind
import me.tbsten.katachi.konsist.declarations.TypeKind

/** [this] with `{F}` made [fileName]. */
internal fun String.fillIn(fileName: String): String = replace("{F}", fileName)

/** Writes the allow list of [case]: package, imports and declarations, in the order Kotlin writes them. */
internal fun KtFileContentScope.writeCase(case: GenCase) {
    for (line in case.packageLines) {
        when {
            line.pattern == null -> `package`(matchingDirectory)
            line.prohibited -> not.`package`(line.pattern)
            else -> `package`(line.pattern)
        }
    }
    for (line in case.importLines) {
        val written = if (line.prohibited) not.`import`(line.pattern) else `import`(line.pattern)
        if (line.except.isNotEmpty()) written.except(*line.except.toTypedArray())
    }
    case.declarationRules?.let { writeList(it) }
}

/** Writes the lines of [list] into this file or class body. */
internal fun DeclarationListScope.writeList(list: GenList) {
    for (entry in list.entries) {
        when (entry) {
            is GenLine -> writeLine(entry)
            is GenAnythingElse -> allowAnythingElse(this, modifiersOf(this, entry.alternatives), anythingElse)
        }
    }
}

private fun DeclarationListScope.writeLine(line: GenLine) {
    val target: DeclarationAllow = if (line.prohibited) not else this
    // A required line is written with required(...), which only the scope itself has.
    val required = line.isRequired
    val modifiers = modifiersOf(this, line.alternatives) +
        line.optional.map { group -> group.map { modifier(it) }.reduce(Modifiers::or).optional() }
    val name = line.name.fillIn(fileName)
    val body: (ClassBodyScope.() -> Unit)? = line.members?.let { members -> { writeList(members) } }
    val kind = line.kinds.first()
    when {
        kind.isType -> {
            val funInterface = line.kinds == listOf(GenKind.Interface) && line.alternatives.any { "fun" in it.keywords }
            val types: TypeKind = line.kinds.map { typeKind(it) }.reduce(TypeKind::or)
            val superclasses = line.superclasses.map { it.fillIn(fileName) }
            val lineBody = body.takeIf { superclasses.isEmpty() }
            val written = if (funInterface) {
                if (required) requiredFunInterface(this, modifiers, `fun`, types, name, lineBody)
                else allowFunInterface(target, modifiers, `fun`, types, name, lineBody)
            } else {
                if (required) requiredType(this, modifiers, types, name, lineBody) else allowType(target, modifiers, types, name, lineBody)
            }
            if (superclasses.isNotEmpty()) written.superclass(*superclasses.toTypedArray(), body = body)
            if (line.except.isNotEmpty()) written.except(*line.except.toTypedArray())
        }
        kind == GenKind.Function -> {
            var written = if (required) requiredFunction(this, modifiers, `fun`, name) else allowFunction(target, modifiers, `fun`, name)
            line.parameters?.let { types ->
                written = written(*types.mapIndexed { index, type -> parameterPatternOf(index, type.fillIn(fileName)) }.toTypedArray())
            }
            if (line.anyArgs) written = written(anyArgs())
            line.returnType?.let { written = written.returns(it.fillIn(fileName)) }
            if (line.except.isNotEmpty()) written.except(*line.except.toTypedArray())
        }
        kind == GenKind.TypeAlias -> {
            val written = if (required) requiredTypeAlias(this, modifiers, `typealias`, name) else allowTypeAlias(target, modifiers, `typealias`, name)
            if (line.except.isNotEmpty()) written.except(*line.except.toTypedArray())
        }
        else -> {
            val properties: PropertyKind = line.kinds.map { if (it == GenKind.Val) `val` else `var` }.reduce(PropertyKind::or)
            val type = line.propertyType?.fillIn(fileName)
            val written = if (required) requiredProperty(this, modifiers, properties, name, type) else allowProperty(target, modifiers, properties, name, type)
            if (line.except.isNotEmpty()) written.except(*line.except.toTypedArray())
        }
    }
}

private fun DeclarationVocabulary.typeKind(kind: GenKind): TypeKind = when (kind) {
    GenKind.Class -> `class`
    GenKind.Interface -> `interface`
    GenKind.Object -> `object`
    else -> error("not a type kind: $kind")
}

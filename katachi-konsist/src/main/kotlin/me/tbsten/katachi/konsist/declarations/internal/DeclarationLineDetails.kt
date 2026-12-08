package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.konsist.declarations.Modifiers

// The detail calls of a declaration line (`context`, `kdoc`, `getter`, `primaryConstructor` and the like): each one only adds a detail rule through [DeclarationLineBuilder.addDetail].

internal fun DeclarationLineBuilder.writeContext(parameters: List<String>) =
    addDetail("context") { ContextRule(parameters.map { detailParameterRule(it.trim(), "context") }) }

internal fun DeclarationLineBuilder.writeTypeParameters(parameters: List<String>) =
    addDetail("typeParameters") { TypeParametersRule(parameters.map { typeParameterRule(it) }) }

internal fun DeclarationLineBuilder.writeKDoc() = addDetail("kdoc") { KDocRule }

internal fun DeclarationLineBuilder.writeBodyKind(kind: BodyKind) = addDetail("body") { BodyRule(kind) }

internal fun DeclarationLineBuilder.writeGetter() = addDetail("getter") { GetterRule }

internal fun DeclarationLineBuilder.writeSetter(modifiers: Modifiers?) = addDetail("setter", setOf(DeclarationKindName.Var)) {
    SetterRule(modifiers?.let { detailModifiers("setter", it) }.orEmpty())
}

internal fun DeclarationLineBuilder.writeDelegate(name: String) = addDetail("delegatedBy") { DelegateRule(detailNameRule(name)) }

internal fun DeclarationLineBuilder.writeBackingField(type: String?) = addDetail("backingField") { BackingFieldRule(type?.let(::detailTypeRule)) }

// parameters: null is `anyArgs()`.
internal fun DeclarationLineBuilder.writePrimaryConstructor(modifiers: Modifiers?, parameters: List<String>?) =
    addDetail("primaryConstructor", setOf(DeclarationKindName.Class)) {
        PrimaryConstructorRule(
            modifiers = modifiers?.let { detailModifiers("primaryConstructor", it) }.orEmpty(),
            parameters = parameters?.map { detailParameterRule(it.trim(), "primaryConstructor") },
        )
    }

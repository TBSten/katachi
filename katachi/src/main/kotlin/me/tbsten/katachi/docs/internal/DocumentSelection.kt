package me.tbsten.katachi.docs.internal

import me.tbsten.katachi.docs.KatachiUnknownDocumentationNameException
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.Group
import me.tbsten.katachi.dsl.internal.Glob

// Which groups and roles a run writes the pages of. The root page has no name, so only Everything has it.
internal class DocumentSelection private constructor(private val names: List<Glob>?) {
    val isEverything: Boolean get() = names == null

    fun includes(qualifiedName: String): Boolean = names == null || names.any { it.matches(qualifiedName) }

    companion object {
        val Everything: DocumentSelection = DocumentSelection(names = null)

        fun of(only: List<String>, architecture: Architecture): DocumentSelection {
            if (only.isEmpty()) return Everything
            val knownNames = documentedNamesOf(architecture)
            return DocumentSelection(
                only.map { entry ->
                    // Asked before compiling: "" is no glob, and `--arg only=App,` reads better as an unknown name.
                    if (entry.isEmpty()) throw KatachiUnknownDocumentationNameException(entry, knownNames)
                    val name = Glob.compile(entry, NAME_SEPARATOR)
                    if (knownNames.none(name::matches)) throw KatachiUnknownDocumentationNameException(entry, knownNames)
                    name
                },
            )
        }
    }
}

private const val NAME_SEPARATOR: Char = '.'

private fun documentedNamesOf(architecture: Architecture): List<String> =
    architecture.roles.filter { it.isDocumented }.map { it.qualifiedName } +
        architecture.groups.flatMap(::documentedNamesOf)

private fun documentedNamesOf(group: Group): List<String> {
    if (!group.isDocumented) return emptyList()
    return listOf(group.qualifiedName) +
        group.roles.filter { it.isDocumented }.map { it.qualifiedName } +
        group.groups.flatMap(::documentedNamesOf)
}

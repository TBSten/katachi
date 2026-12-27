package me.tbsten.katachi.docs.internal

import me.tbsten.katachi.docs.KatachiDocumentPathCaseCollisionException
import me.tbsten.katachi.docs.KatachiDocumentPathCollisionException
import me.tbsten.katachi.dsl.DeclarationSite

internal class GeneratedDocuments(
    val pages: Map<String, String>,
    // Every page of the definition, also the ones the selection left out.
    val produced: Set<String>,
) {
    // "3 of 28" when the selection left pages out, "28" when it did not.
    fun describeCount(): String =
        if (pages.size == produced.size) "${pages.size}" else "${pages.size} of ${produced.size}"
}

internal class Owner(val label: String, val declaredAt: DeclarationSite) {
    fun describe(): String = label + writtenAt(declaredAt)
}

// Refuses two owners of one path, also when the selection leaves both of them out.
internal class Documents(val selection: DocumentSelection) {
    private val contents = LinkedHashMap<String, String>()
    private val owners = LinkedHashMap<String, Owner>()

    val pages: Map<String, String> get() = contents

    fun put(path: String, owner: Owner, isSelected: Boolean, content: () -> String) {
        val first = owners[path]
        if (first != null) {
            throw KatachiDocumentPathCollisionException(
                path = path,
                declaration = owner.label,
                declaredAt = owner.declaredAt,
                firstDeclaration = first.label,
                firstDeclaredAt = first.declaredAt,
            )
        }
        owners[path] = owner
        if (isSelected) contents[path] = content()
    }

    fun checkedPaths(): Set<String> {
        val collisions = owners.keys
            .groupBy { it.lowercase() }
            .values
            .filter { it.size > 1 }
        if (collisions.isNotEmpty()) {
            throw KatachiDocumentPathCaseCollisionException(
                collisions = collisions,
                owners = collisions.flatten().associateWith { owners[it]?.describe().orEmpty() },
            )
        }
        return owners.keys
    }
}

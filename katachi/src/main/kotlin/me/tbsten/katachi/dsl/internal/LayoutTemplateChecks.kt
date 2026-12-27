package me.tbsten.katachi.dsl.internal

import me.tbsten.katachi.dsl.KatachiDuplicateTemplateIdException
import me.tbsten.katachi.dsl.KatachiMissingTemplateIdException
import me.tbsten.katachi.dsl.KatachiTemplateOnSymlinkException
import me.tbsten.katachi.dsl.KatachiTemplateOnWildcardException
import me.tbsten.katachi.dsl.Role

// Checked after flattening has walked every node, once per role, not where `.template { }` is called; a wildcard
// module key's repeats of one LayoutTemplate count once.
internal fun requireTemplatesAreWellFormed(role: Role, nodes: Set<LayoutNode>) {
    for (node in nodes) {
        val template = node.metadata[Template] ?: continue
        if (node.symlink != null) {
            throw KatachiTemplateOnSymlinkException(
                role = role.qualifiedName,
                path = node.pathWithCaptureNames(),
                declaredAt = template.declaredAt,
            )
        }
        if (node.hasUnnamedWildcardInChain()) {
            throw KatachiTemplateOnWildcardException(
                role = role.qualifiedName,
                path = node.pathWithCaptureNames(),
                declaredAt = template.declaredAt,
            )
        }
    }
    // Every node a wildcard module key's expansion attached a template to -- distinct
    // `LayoutTemplate` instances that share a `moduleExpansionGroup` -- is one template, not
    // several: see `LayoutTemplate.equals`.
    val templates = nodes.mapNotNull { it.metadata[Template] }.distinct()
    if (templates.size <= 1) return
    val missing = templates.filter { it.id == null }
    if (missing.isNotEmpty()) {
        val first = missing.first()
        throw KatachiMissingTemplateIdException(
            role = role.qualifiedName,
            declaredAt = first.declaredAt,
            otherIds = (templates - first).mapNotNull { it.id },
        )
    }
    // Every template has an id past this point, so pairing each with its own id (rather than
    // grouping by the nullable `LayoutTemplate.id` directly) is what lets the duplicate below be
    // reported with a non-null one.
    val byId: Map<String, List<LayoutTemplate>> = templates
        .mapNotNull { template -> template.id?.let { it to template } }
        .groupBy({ it.first }, { it.second })
    val duplicate = byId.entries.firstOrNull { it.value.size > 1 } ?: return
    throw KatachiDuplicateTemplateIdException(
        role = role.qualifiedName,
        id = duplicate.key,
        firstDeclaredAt = duplicate.value[0].declaredAt,
        declaredAt = duplicate.value[1].declaredAt,
    )
}

// A module key's wildcards can never be named, so any wildcard in a module directory counts as unnamed.
private fun LayoutNode.hasUnnamedWildcardInChain(): Boolean {
    var current: LayoutNode? = this
    while (current != null) {
        val unnamed = if (current.place) {
            GlobLexer.hasGlobWildcard(current.segment)
        } else {
            current.hasOwnUnnamedWildcard()
        }
        if (unnamed) return true
        current = current.parent
    }
    return false
}

// A derived capture counts as named (filled from its plain capture); compared by count, not character by
// character.
private fun LayoutNode.hasOwnUnnamedWildcard(): Boolean {
    if (segment == "**") return true
    // `?`, `[...]` and `{...}` cannot be given a name, so any of them is a wildcard nothing names.
    if (GlobLexer.hasNonCapturingWildcard(segment)) return true
    val namedCount = captureSegment?.captures?.size ?: 0
    return GlobLexer.capturingStarCount(segment) > namedCount
}

private fun LayoutNode.pathWithCaptureNames(): String {
    val segments = generateSequence(this) { it.parent }
        .map { it.captureSegment?.display() ?: it.segment }
        .filter { it.isNotEmpty() }
        .toList()
        .asReversed()
    return segments.joinToString("/")
}

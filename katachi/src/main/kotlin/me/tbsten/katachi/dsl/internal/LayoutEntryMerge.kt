package me.tbsten.katachi.dsl.internal

import me.tbsten.katachi.dsl.KatachiConflictingLayoutMetadataException
import me.tbsten.katachi.dsl.KatachiDuplicateTemplateException
import me.tbsten.katachi.dsl.LayoutEntry

// synthetic is ANDed (a user-written `build.gradle.kts` at the same path makes it theirs); place is ORed.
internal fun LayoutEntry.mergedWith(other: LayoutEntry): LayoutEntry = LayoutEntry(
    path = path,
    glob = glob,
    kind = kind,
    required = required || other.required,
    role = role,
    declaredAt = declaredAt,
    description = description ?: other.description,
    synthetic = synthetic && other.synthetic,
    place = place || other.place,
    // Kept from the first declaration, as the description above is: a path two blocks reached
    // was written once in each of them, and the first one is the one a report already points at.
    modulePath = modulePath ?: other.modulePath,
    pathInModule = pathInModule,
    captureVariants = mergedCaptureVariants(captureVariants, other.captureVariants),
    // At most one side ever carries a template -- mergedMetadata already turned two into
    // KatachiDuplicateTemplateException -- so whichever side is non-null is templateCaptures
    // itself, not a guess at captureVariants's order. See LayoutEntry.templateCaptures.
    templateCaptures = templateCaptures ?: other.templateCaptures,
    metadata = mergedMetadata(this, other),
    symlink = symlink,
)

// Template is compared by identity, so two `.template { }` on one path collide as
// KatachiDuplicateTemplateException.
private fun mergedMetadata(first: LayoutEntry, second: LayoutEntry): MetadataValues =
    first.metadata.mergedWith(second.metadata) { key, firstValue, secondValue ->
        if (key === Template) {
            val firstTemplate = Template.valueOf(firstValue)
            val secondTemplate = Template.valueOf(secondValue)
            throw KatachiDuplicateTemplateException(
                role = first.role.qualifiedName,
                path = first.path,
                firstDeclaredAt = firstTemplate.declaredAt,
                declaredAt = secondTemplate.declaredAt,
            )
        }
        throw KatachiConflictingLayoutMetadataException(
            role = first.role.qualifiedName,
            path = first.path,
            key = key.toString(),
            firstDeclaredAt = first.declaredAt,
            declaredAt = second.declaredAt,
        )
    }

// A declaration naming nothing is kept as NONE once another named something, so template generation sees the
// unnamed `*`.
private fun mergedCaptureVariants(first: List<LayoutCaptures>, second: List<LayoutCaptures>): List<LayoutCaptures> {
    if (first.isEmpty() && second.isEmpty()) return emptyList()
    return (first.ifEmpty { listOf(LayoutCaptures.NONE) } + second.ifEmpty { listOf(LayoutCaptures.NONE) }).distinct()
}

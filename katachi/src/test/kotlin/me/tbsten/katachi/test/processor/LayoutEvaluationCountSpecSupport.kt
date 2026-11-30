package me.tbsten.katachi.test.processor

import me.tbsten.katachi.dsl.LayoutEntry

/** Every field of an entry, the declaration site included, so that "the same" means the same. */
internal fun List<LayoutEntry>.everything(): List<String> = map { entry ->
    listOf(
        entry.path,
        entry.kind,
        entry.required,
        entry.role.qualifiedName,
        entry.declaredAt,
        entry.description,
        entry.synthetic,
        entry.place,
        entry.modulePath,
        entry.pathInModule,
    ).joinToString(" | ")
}

package me.tbsten.katachi.test.konsist.declarations

import me.tbsten.katachi.test.pbt.chance
import me.tbsten.katachi.test.pbt.pick

/*
 * The source half of a random case: for each line the declarations that follow it, for each
 * `allow(..., anythingElse)` some it allows, and the imports the import lines allow.
 */

/** The declarations of [list], in random order: what each line was made for, and what only `allow(..., anythingElse)` allows. */
internal fun GenContext.sourceOf(list: GenList, placement: GenPlacement, depth: Int, container: GenKind?): List<SrcDecl> {
    val instances = list.lines.withIndex().flatMap { (index, line) -> instancesOf(line, index, placement, depth, container) }
    val anythingElse = list.anythingElse.flatMap { it.alternatives }
    val free = if (anythingElse.isEmpty()) {
        emptyList()
    } else {
        // A class a line named * also matches is that line's, whose members it then decides: no Helper is made of such a kind.
        val takenTypes = list.lines.filter { it.isBareWildcard && !it.prohibited }.flatMap { it.kinds }.filter { it.isType }.toSet()
        List(random.nextInt(0, 3)) { freeDeclaration(random.pick(anythingElse), placement, container, takenTypes) }
    }
    return (instances + free).shuffled(random)
}

private fun GenContext.instancesOf(line: GenLine, index: Int, placement: GenPlacement, depth: Int, container: GenKind?): List<SrcDecl> {
    if (line.prohibited) return emptyList()
    val count = when {
        line.isRequired && '*' !in line.name -> 1
        line.isRequired -> random.nextInt(1, 3)
        '*' !in line.name -> random.nextInt(0, 2)
        else -> random.nextInt(0, 3)
    }
    return List(count) { n ->
        val kind = random.pick(line.kinds)
        val name = when {
            '*' !in line.name -> line.name.fillIn(fileName)
            line.isBareWildcard -> nameOf(kind, if (stemsLeft > 0) stem() else "Spare${number()}")
            else -> line.name.removeSuffix("*") + listOf("One", "Two")[n]
        }
        instanceOf(line, kind, name, index, placement, depth, container)
    }
}

/** A declaration only an `allow(..., anythingElse)` alternative allows: named `Helper<n>`, carrying what [alternative] asks for. */
private fun GenContext.freeDeclaration(
    alternative: GenModifiers,
    placement: GenPlacement,
    container: GenKind?,
    takenTypes: Set<GenKind>,
): SrcDecl {
    val kind = random.pick((if (placement == GenPlacement.File) GenKind.entries else GenKind.entries - GenKind.TypeAlias) - takenTypes)
    val keywords = if ("public" in alternative.keywords && random.chance(50)) alternative.keywords - "public" else alternative.keywords
    return plainDeclaration(kind, nameOf(kind, "Helper") + number(), keywords, alternative.annotations.map { spellAnnotation(it) }, container)
}

/** A declaration of [kind] that writes nothing but [keywords] and [annotations]: no type, no parameter, no member. */
internal fun plainDeclaration(
    kind: GenKind,
    name: String,
    keywords: List<String>,
    annotations: List<String>,
    container: GenKind?,
): SrcDecl = when (kind) {
    GenKind.Function -> SrcDecl(kind, name, keywords, annotations, body = if (container == GenKind.Interface) GenBody.None else GenBody.Block)
    GenKind.Val, GenKind.Var -> SrcDecl(kind, name, keywords, annotations, body = GenBody.Expression)
    GenKind.TypeAlias -> SrcDecl(kind, name, keywords, annotations)
    else -> SrcDecl(kind, name, keywords, annotations, members = emptyList())
}

/** Whether the import lines allow [path]: some allowed line matches it, and no `not.` line does. */
internal fun importAllowed(lines: List<GenImportLine>, path: String): Boolean =
    lines.none { it.prohibited && importLineMatches(it.pattern, it.except, path) } &&
        lines.any { !it.prohibited && importLineMatches(it.pattern, it.except, path) }

/** The import lines of a case (when [check] is `false`, only the one the annotations' imports need) and imports that follow them, the annotations' imports among them. */
internal fun GenContext.importsOf(check: Boolean, options: GenOptions): Pair<List<GenImportLine>, List<GenImport>> {
    if (!check) {
        // Deny by default: with no import line, a source that follows the rules imports nothing, so
        // the annotations' imports need the one line that allows them.
        if (annotationImports.isEmpty()) return emptyList<GenImportLine>() to emptyList()
        return listOf(GenImportLine("com.example.annotations.*")) to annotationImports.map(::importOf)
    }
    val lines = ALLOWED_IMPORT_PATTERNS.shuffled(random).take(random.nextInt(1, 4)).map { GenImportLine(it) }.toMutableList()
    if (random.chance(40)) lines += GenImportLine(EXACT_IMPORT)
    if (options.exceptImport) {
        val (pattern, except) = PROHIBITED_IMPORTS.first { it.second.isNotEmpty() }
        lines += GenImportLine(pattern, prohibited = true, except = except)
    } else if (options.prohibitedImport || random.chance(40)) {
        val (pattern, except) = random.pick(PROHIBITED_IMPORTS)
        lines += GenImportLine(pattern, prohibited = true, except = if (random.chance(50)) except else emptyList())
    }
    if (annotationImports.any { !importAllowed(lines, it) }) lines += GenImportLine("com.example.annotations.*")
    val paths = linkedSetOf<String>()
    for (line in lines.filterNot { it.prohibited }) {
        IMPORT_TABLE.keys.filter { importLineMatches(line.pattern, line.except, it) && importAllowed(lines, it) }
            .shuffled(random).take(random.nextInt(0, 3)).forEach { paths += it }
        if (line.pattern == EXACT_IMPORT && random.chance(70)) paths += line.pattern
    }
    paths += annotationImports
    return lines.shuffled(random) to paths.shuffled(random).map(::importOf)
}

/** [path] as an import, now and then with an alias -- never for an annotation's import, which the source writes by its own name. */
private fun GenContext.importOf(path: String): GenImport =
    GenImport(path, alias = "Alias${number()}".takeIf { !path.endsWith("*") && path !in annotationImports && random.chance(15) })

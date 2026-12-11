package me.tbsten.katachi.test.konsist.declarations

import me.tbsten.katachi.test.pbt.chance
import me.tbsten.katachi.test.pbt.pick
import me.tbsten.katachi.test.pbt.pickOrNull

/**
 * Modifiers a line of [kinds] may make `.optional()` without changing how its declarations are
 * written: no `abstract`, `lateinit`, `const` or `companion`, which take a body, an initializer or a name away.
 */
internal fun optionalCandidatesOf(kind: GenKind, placement: GenPlacement): List<String> {
    val member = placement == GenPlacement.ClassBody
    return when (kind) {
        GenKind.Class -> listOf("open", "data") + if (member) listOf("inner") else emptyList()
        GenKind.Interface -> listOf("sealed")
        GenKind.Object -> listOf("data")
        GenKind.Function -> listOf("suspend", "inline", "operator", "infix", "tailrec") + if (member) listOf("override", "open") else emptyList()
        GenKind.Val, GenKind.Var -> if (member) listOf("override", "open") else emptyList()
        GenKind.TypeAlias -> emptyList()
    }
}

/**
 * The `.optional()` values of a line, now and then: a visibility (or two joined with `or`) when
 * the line asks for none, and a modifier of its kind that fits with every alternative.
 */
internal fun GenContext.optionalGroupsOf(kinds: List<GenKind>, alternatives: List<GenModifiers>, placement: GenPlacement): List<List<String>> {
    val asked = alternatives.flatMap { it.keywords }.toSet()
    val visibility = if (asked.none { it in VISIBILITIES } && random.chance(30)) {
        random.pick(
            listOf(listOf("internal"), listOf("private"), listOf("internal", "private")) +
                if (placement == GenPlacement.ClassBody) listOf(listOf("protected"), listOf("internal", "protected")) else emptyList(),
        )
    } else {
        null
    }
    val kind = kinds.singleOrNull()
    val specific = kind?.let { optionalCandidatesOf(it, placement) }.orEmpty()
        // A fun interface cannot be sealed. Konsist 0.17.3 reads no supertype of a `companion data object`.
        .filter { candidate -> alternatives.all { fitsWith(candidate, it.keywords) } && !(candidate == "sealed" && "fun" in asked) }
        .filter { candidate -> !(candidate == "data" && "companion" in asked) }
    val modifier = random.pickOrNull(specific)?.takeIf { random.chance(25) }
    return listOfNotNull(visibility, modifier?.let { listOf(it) })
}

/** A line named after the file: `{F}`, `Default{F} : {F}`, `{F}Keys`, `create{F}`. */
internal fun GenContext.fileNameLine(): GenLine? {
    val name = fileNameName(listOf("{F}", "Default{F}", "{F}Keys", "create{F}")) ?: return null
    val kind = when (name) {
        "{F}" -> random.pick(listOf(GenKind.Class, GenKind.Interface))
        "Default{F}" -> GenKind.Class
        "{F}Keys" -> GenKind.Object
        else -> GenKind.Function
    }
    return GenLine(
        kinds = listOf(kind),
        alternatives = listOf(GenModifiers(listOfNotNull(random.pickOrNull(listOf("public", "internal")).takeIf { random.chance(40) }))),
        name = name,
        superclasses = if (name == "Default{F}") listOf(FILE_SUPERTYPE.pattern) else emptyList(),
        returnType = if (kind == GenKind.Function && random.chance(50)) UNIT_SAMPLE.pattern else null,
        required = true,
    )
}

internal fun GenContext.superclassPatterns(): List<String> {
    val picked = SUPERTYPE_SAMPLES.shuffled(random).take(random.nextInt(1, 3)).map { it.pattern }
    // Repository<User> and Repository<*> both match Repository<User>: changing one would go unnoticed.
    return if (picked.size > 1 && picked.all { it.startsWith("Repository") }) picked.take(1) else picked
}

internal val FILE_KINDS: List<GenKind> = GenKind.entries

internal val MEMBER_KINDS: List<GenKind> = GenKind.entries - GenKind.TypeAlias

internal val KIND_PAIRS: List<List<GenKind>> = listOf(
    listOf(GenKind.Class, GenKind.Interface),
    listOf(GenKind.Class, GenKind.Object),
    listOf(GenKind.Interface, GenKind.Object),
    listOf(GenKind.Val, GenKind.Var),
)

/**
 * The kinds and the modifier alternatives of a line. A [bare] line (named `*`) always asks for
 * something a declaration that writes no modifier lacks, so that it never takes in one a
 * property adds.
 */
internal fun GenContext.lineShape(placement: GenPlacement, bare: Boolean): Pair<List<GenKind>, List<GenModifiers>> {
    if (random.chance(15)) return random.pick(KIND_PAIRS) to visibilityAlternatives(placement, bare, mustAsk = bare)
    val kind = random.pick(if (placement == GenPlacement.File) FILE_KINDS else MEMBER_KINDS)
    val specific = random.pickOrNull(specificModifiersOf(kind, placement))?.takeIf { random.chance(35) }
    val annotation = random.pickOrNull(ANNOTATION_SPELLINGS.keys.toList())?.takeIf { random.chance(20) }
    val expectOrActual = random.pick(listOf("expect", "actual")).takeIf { placement == GenPlacement.File && random.chance(4) }
    val visibilities = visibilityAlternatives(placement, bare, mustAsk = bare && specific == null && annotation == null)
    val alternatives = visibilities.map { visibility ->
        GenModifiers(
            keywords = visibility.keywords + listOfNotNull(expectOrActual, specific),
            annotations = listOfNotNull(annotation),
        )
    }
    // Now and then an `or` of modifiers one declaration can carry together, `(suspend or inline)`:
    // at least one of them, and the source may write more than one.
    val single = alternatives.singleOrNull()
    if (kind == GenKind.Function && single != null && random.chance(15)) {
        val choices = (OR_CHOICES - single.keywords.toSet()).shuffled(random).take(2)
        return listOf(kind) to choices.map { single.copy(keywords = single.keywords + it) }
    }
    return listOf(kind) to alternatives
}

/** Modifiers of a fun that do not exclude each other, for an `or` a declaration may meet with several of them. */
internal val OR_CHOICES: List<String> = listOf("suspend", "inline", "operator", "infix", "tailrec")

internal fun GenContext.visibilityAlternatives(placement: GenPlacement, bare: Boolean, mustAsk: Boolean): List<GenModifiers> {
    val roll = random.nextInt(100)
    val asked = when {
        roll < 15 -> listOf("internal")
        roll < 35 -> listOf("private")
        roll < 45 -> listOf("internal", "private")
        roll < 50 && placement == GenPlacement.ClassBody -> listOf("protected")
        roll < 60 && !bare -> listOf("public")
        else -> emptyList()
    }
    if (asked.isEmpty() && mustAsk) return listOf(GenModifiers(listOf("private")))
    if (asked.isEmpty()) return listOf(GenModifiers())
    return asked.map { GenModifiers(listOf(it)) }
}

/** The modifiers other than a visibility that a declaration of [kind] can take at [placement]. */
internal fun specificModifiersOf(kind: GenKind, placement: GenPlacement): List<String> {
    val member = placement == GenPlacement.ClassBody
    return when (kind) {
        GenKind.Class -> listOf("data", "sealed", "enum", "value", "annotation", "abstract", "open") + if (member) listOf("inner") else emptyList()
        GenKind.Interface -> listOf("sealed", "fun")
        GenKind.Object -> listOf("data") + if (member) listOf("companion") else emptyList()
        GenKind.Function -> listOf("suspend", "inline", "operator", "infix", "tailrec") +
            if (member) listOf("override", "open", "abstract") else emptyList()
        GenKind.Val -> listOf("const") + if (member) listOf("override", "open", "abstract") else emptyList()
        GenKind.Var -> listOf("lateinit") + if (member) listOf("override", "open") else emptyList()
        GenKind.TypeAlias -> emptyList()
    }
}

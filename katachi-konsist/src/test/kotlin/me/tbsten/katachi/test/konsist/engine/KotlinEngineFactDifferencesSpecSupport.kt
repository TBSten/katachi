package me.tbsten.katachi.test.konsist.engine

import me.tbsten.katachi.konsist.declarations.internal.AnnotationFact
import me.tbsten.katachi.konsist.declarations.internal.DeclarationFact
import me.tbsten.katachi.konsist.declarations.internal.KtFileFacts
import me.tbsten.katachi.konsist.declarations.internal.ModifierName
import me.tbsten.katachi.konsist.declarations.internal.ParameterFact
import me.tbsten.katachi.konsist.declarations.internal.TypeText

/**
 * Every fact of [facts] the matching reads, under a key that says whose it is and which fact:
 * `/class UserRepository#0/fun load#0|parameters`. Two readings of one file differ where their values under one key do.
 */
internal fun factsByKey(facts: KtFileFacts): Map<String, String> = buildMap {
    put("|package", "${facts.packageName} @${facts.packageLine}")
    put("|imports", facts.imports.joinToString { "${it.path} @${it.line}" })
    put("|fileAnnotations", facts.fileAnnotations.joinToString { "${it.written} @${it.line} ${describe(it.annotation)}" })
    putDeclarations(facts.declarations, "")
}

private fun MutableMap<String, String>.putDeclarations(declarations: List<DeclarationFact>, container: String) {
    val seen = HashMap<String, Int>()
    for (fact in declarations) {
        val name = "${fact.kind.keyword} ${fact.name}"
        val key = "$container/$name#${seen.merge(name, 1, Int::plus)?.minus(1)}"
        val details = fact.details
        put("$key|declared", "yes")
        put("$key|line", fact.line.toString())
        put("$key|modifiers", describe(fact.modifiers))
        put("$key|annotations", fact.annotations.joinToString(transform = ::describe))
        put("$key|receiver", describe(fact.receiver))
        put("$key|supertypes", fact.supertypes.joinToString { "${it.written} / ${it.withoutArguments} / ${it.canonical}" })
        put("$key|propertyType", describe(fact.propertyType))
        put("$key|parameters", fact.parameters?.joinToString(transform = ::describe).toString())
        put("$key|returnType", "${describe(fact.returnType)} written=${fact.returnTypeWritten}")
        put("$key|inConstructor", fact.inConstructor.toString())
        put("$key|contextParameters", details.contextParameters.joinToString(transform = ::describe))
        put(
            "$key|typeParameters",
            details.typeParameters.joinToString { "${it.name} ${it.modifiers.sorted()} : ${it.bounds.joinToString(transform = ::describe)}" },
        )
        put("$key|kdoc", details.hasKDoc.toString())
        put("$key|body", details.body.toString())
        put(
            "$key|property",
            details.property?.let {
                "getter=${it.hasGetter} setter=${it.hasSetter} ${describe(it.setterModifiers)} by=${it.delegate} " +
                    "field=${it.hasBackingField}:${describe(it.backingFieldType)}"
            }.toString(),
        )
        put(
            "$key|primaryConstructor",
            details.primaryConstructor?.let { "${describe(it.modifiers)} (${it.parameters.joinToString(transform = ::describe)})" }.toString(),
        )
        put("$key|members", (fact.members != null).toString())
        fact.members?.let { putDeclarations(it, key) }
    }
}

private fun describe(modifiers: Set<ModifierName>): String = modifiers.sortedBy { it.ordinal }.joinToString(" ", "[", "]") { it.keyword }

private fun describe(type: TypeText?): String = type?.let { "${it.written} ~ ${it.canonical}" }.toString()

private fun describe(parameter: ParameterFact): String =
    "${parameter.modifiers.sorted()} ${parameter.name}: ${describe(parameter.type)} = ${parameter.defaultValue}"

private fun describe(annotation: AnnotationFact): String =
    "@${annotation.target}:${annotation.simpleName}(${annotation.arguments}) ${annotation.qualifiedCandidates.sorted()}"

/**
 * One fact the two readings of a file disagree on.
 *
 * [knownCause] names the reading rule behind it when the two sides are known to read that fact by different rules,
 * and is `null` for a disagreement nobody has explained yet.
 */
internal class FactDifference(val key: String, val konsist: String?, val engine: String?, val knownCause: String?) {
    /** The fact's name; a declaration only one reading has is `only in Konsist` or `only in the engine`. */
    val category: String
        get() = when {
            !key.endsWith("|declared") -> key.substringAfterLast('|')
            konsist == null -> "only in the engine"
            else -> "only in Konsist"
        }

    override fun toString(): String = "$key\n    Konsist: $konsist\n    engine:  $engine" + knownCause?.let { "\n    cause:   $it" }.orEmpty()
}

/** Konsist gives a `val` or `var` of a primary constructor the KDoc of its class (where `@property` is written), not its own. */
internal const val CONSTRUCTOR_PROPERTY_KDOC: String = "constructor property: Konsist answers for the KDoc of the class, the engine for the property's own"

/** The Konsist side counts the lines of a leading comment off the text, up to its first comment closer. */
internal const val COMMENT_INSIDE_KDOC: String = "comment marker inside the KDoc: the Konsist side's line is still inside the comment"

/** Konsist looks for a KDoc among the declaration's own children; one between an annotation and a modifier is a child of the modifier list. */
internal const val KDOC_INSIDE_MODIFIERS: String = "KDoc between an annotation and a modifier: Konsist does not take it for the declaration's, the engine (as Kotlin does) does"

private val COMMENT_LINE_STARTS: List<String> = listOf("/*", "*", "//")

/**
 * Where [konsist] and [engine], two readings of [source], disagree. A declaration only one of them has is one
 * difference, not one per fact.
 */
internal fun differencesOf(konsist: KtFileFacts, engine: KtFileFacts, source: String): List<FactDifference> {
    val left = factsByKey(konsist)
    val right = factsByKey(engine)
    val missing = (left.keys + right.keys).filter { it.endsWith("|declared") && (it !in left || it !in right) }.map { it.removeSuffix("|declared") }
    val lines = source.lines()
    return (left.keys + right.keys).distinct()
        .filter { key -> left[key] != right[key] }
        .filter { key -> missing.none { key.startsWith("$it/") || (key.startsWith("$it|") && key != "$it|declared") } }
        .map { key -> FactDifference(key, left[key], right[key], knownCauseOf(key, left, right, lines)) }
}

private fun knownCauseOf(key: String, konsist: Map<String, String>, engine: Map<String, String>, lines: List<String>): String? {
    val declaration = key.substringBeforeLast('|')
    return when (key.substringAfterLast('|')) {
        "kdoc" -> when {
            konsist["$declaration|inConstructor"] == "true" && konsist[key] == konsist["${declaration.substringBeforeLast('/')}|kdoc"] ->
                CONSTRUCTOR_PROPERTY_KDOC
            konsist[key] == "false" && lines.getOrNull((engine["$declaration|line"]?.toIntOrNull() ?: 0) - 1).orEmpty().trimStart().startsWith("@") ->
                KDOC_INSIDE_MODIFIERS
            else -> null
        }
        "line" -> {
            val from = konsist[key]?.toIntOrNull()
            val to = engine[key]?.toIntOrNull()
            COMMENT_INSIDE_KDOC.takeIf {
                from != null && to != null && from < to &&
                    (from until to).all { line -> COMMENT_LINE_STARTS.any { lines.getOrNull(line - 1).orEmpty().trimStart().startsWith(it) } }
            }
        }
        else -> null
    }
}

/** How many facts of [facts] the comparison reads: every key of [factsByKey] but the markers of a declaration's presence. */
internal fun factCountOf(facts: KtFileFacts): Int = factsByKey(facts).keys.count { !it.endsWith("|declared") }

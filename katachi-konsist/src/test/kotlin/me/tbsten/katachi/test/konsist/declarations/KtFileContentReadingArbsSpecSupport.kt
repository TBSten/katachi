package me.tbsten.katachi.test.konsist.declarations

import kotlin.random.Random
import me.tbsten.katachi.konsist.declarations.internal.DeclarationFact
import me.tbsten.katachi.konsist.declarations.internal.DeclarationKindName
import me.tbsten.katachi.konsist.declarations.internal.KtFileFacts
import me.tbsten.katachi.konsist.declarations.internal.ModifierName

/*
 * The reading property (plan P2): files that write the same kinds of declaration in many ways, and
 * what reading each declaration should give. The expected values are written down with each way of
 * writing (the canonical form of a type, the supertypes after the header's `:`), not worked out by
 * katachi's own reading.
 *
 * A file is a header seed and one seed per declaration written directly in it, so that the shrinker
 * can drop declarations; everything about a declaration, its members included, comes from its seed.
 */

/** One file for the reading property. */
internal data class ReadCase(val header: Long, val declarations: List<Long>) {
    /** The same file with one of its declarations left out. */
    fun shrinks(): List<ReadCase> =
        declarations.indices.map { index -> copy(declarations = declarations.filterIndexed { i, _ -> i != index }) }
}

internal fun Random.readCase(): ReadCase = ReadCase(nextLong(), List(nextInt(1, 6)) { nextLong() })

/** What reading one declaration should give. */
internal data class ExpectedFact(
    val kind: GenKind,
    val name: String,
    val modifiers: Set<String>,
    /** Each annotation's simple name and a full name it may stand for. */
    val annotations: List<Pair<String, String>>,
    /** Each supertype, canonical, and canonical without its type arguments. */
    val supertypes: List<Pair<String, String>>,
    val propertyType: String?,
    val parameters: List<String>?,
    val returnType: String?,
    val returnTypeWritten: Boolean,
    val line: Int,
    val members: List<ExpectedFact>?,
)

/** The file written out, with what reading it should give. */
internal class ReadFile(
    val text: String,
    val packageName: String,
    val packageLine: Int,
    /** Each import as the facts hold it, with its line. */
    val imports: List<Pair<String, Int>>,
    val declarations: List<ExpectedFact>,
)

/** One line per declaration (members indented under their class), holding every fact the property compares. */
internal fun describeExpected(declarations: List<ExpectedFact>, indent: String = ""): List<String> = declarations.flatMap { fact ->
    val head = describe(
        indent,
        fact.kind.keyword,
        fact.name,
        fact.modifiers.sortedBy { keyword -> ModifierName.entries.first { it.keyword == keyword }.ordinal },
        fact.annotations.map { (simple, full) -> "$simple->$full" },
        fact.supertypes.map { (canonical, byName) -> "$canonical/$byName" },
        fact.propertyType,
        fact.parameters,
        fact.returnType?.let { it + if (fact.returnTypeWritten) "" else " (implied)" },
        fact.line,
    )
    listOf(head) + describeExpected(fact.members.orEmpty(), "$indent  ")
}

/**
 * [facts] as [describeExpected] writes the expected ones. An annotation shows the full name [expected] gives it
 * when that name is among the ones the facts say it may stand for.
 */
// Enum entries, `init` blocks and secondary constructors are read too, but this reading writes them as noise only
// (KtFileContentClassMemberSpec asks about them), so they are left out here.
internal fun describeActual(facts: List<DeclarationFact>, expected: List<ExpectedFact>, indent: String = ""): List<String> =
    facts.filterNot { it.kind in CLASS_BODY_ONLY_KINDS }.mapIndexed { index, fact -> fact to expected.getOrNull(index) }.flatMap { (fact, expectedFact) ->
        val head = describe(
            indent,
            fact.kind.keyword,
            fact.name,
            fact.modifiers.sortedBy { it.ordinal }.map { it.keyword },
            fact.annotations.mapIndexed { i, annotation ->
                val full = expectedFact?.annotations?.getOrNull(i)?.second
                val reached = if (full != null && full in annotation.qualifiedCandidates) full else "(not among ${annotation.qualifiedCandidates})"
                annotation.simpleName + "->" + reached
            },
            fact.supertypes.map { "${it.canonical}/${it.withoutArguments}" },
            fact.propertyType?.canonical,
            fact.parameters?.map { "${it.name}: ${it.type.canonical}" },
            fact.returnType?.let { it.canonical + if (fact.returnTypeWritten) "" else " (implied)" },
            fact.line ?: -1,
        )
        listOf(head) + describeActual(fact.members.orEmpty(), expectedFact?.members.orEmpty(), "$indent  ")
    }

private fun describe(
    indent: String,
    kind: String,
    name: String,
    modifiers: List<String>,
    annotations: List<String>,
    supertypes: List<String>,
    propertyType: String?,
    parameters: List<String>?,
    returnType: String?,
    line: Int,
): String = buildString {
    append(indent).append(kind).append(" [").append(name).append("] line ").append(line)
    if (modifiers.isNotEmpty()) append(" modifiers=").append(modifiers)
    if (annotations.isNotEmpty()) append(" annotations=").append(annotations)
    if (supertypes.isNotEmpty()) append(" supertypes=").append(supertypes)
    propertyType?.let { append(" type=").append(it) }
    parameters?.let { append(" parameters=").append(it) }
    returnType?.let { append(" returns=").append(it) }
}

/** The package and the imports of [facts], written the way [describeHeader] writes the expected ones. */
internal fun describeActualHeader(facts: KtFileFacts): List<String> =
    listOf("package ${facts.packageName} line ${facts.packageLine}") + facts.imports.map { "import ${it.path} line ${it.line}" }

internal fun describeHeader(file: ReadFile): List<String> =
    listOf("package ${file.packageName} line ${file.packageLine}") + file.imports.map { (path, line) -> "import $path line $line" }

private val CLASS_BODY_ONLY_KINDS: Set<DeclarationKindName> =
    setOf(DeclarationKindName.EnumEntry, DeclarationKindName.Init, DeclarationKindName.Constructor)

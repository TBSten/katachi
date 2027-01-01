package me.tbsten.katachi.konsist.declarations.internal

internal sealed interface KtFileFinding

internal class DeclarationListContext(
    val rules: DeclarationListRules,
    val containers: List<DeclarationFact>,
    // How many declarations of the list each line allows, compared by identity: a line is the same line only as itself.
    val matched: Map<DeclarationListEntry, Int>,
) {
    val container: DeclarationFact? get() = containers.lastOrNull()

    fun qualified(name: String): String = (containers.map { it.name } + name).joinToString(".")

    // An extension is named after its receiver (`String.toDto`), so that two of one name in one file stay two baseline entries.
    fun qualified(fact: DeclarationFact): String =
        qualified(fact.receiver?.written?.takeIf { it.isNotEmpty() }?.let { "$it.${fact.name}" } ?: fact.name)

    fun matchedBy(entry: DeclarationListEntry): Int = matched[entry] ?: 0

    fun isMissing(entry: DeclarationListEntry): Boolean = matchedBy(entry) < entry.minCount

    fun isFull(entry: DeclarationListEntry): Boolean = entry.maxCount?.let { matchedBy(entry) >= it } ?: false

    override fun toString(): String = "DeclarationListContext(${containers.map { it.name }})"
}

internal class UnexpectedDeclaration(
    val fact: DeclarationFact,
    val list: DeclarationListContext,
    val unclaimed: List<DeclarationRule>,
) : KtFileFinding

internal class ProhibitedDeclaration(
    val fact: DeclarationFact,
    val rule: DeclarationRule,
    val list: DeclarationListContext,
) : KtFileFinding

internal class MismatchedDeclaration(
    val fact: DeclarationFact,
    val rule: DeclarationRule,
    val list: DeclarationListContext,
    val differences: List<String>,
) : KtFileFinding

internal class MissingDeclaration(
    val rule: DeclarationRule,
    val list: DeclarationListContext,
    val found: DeclarationFact?,
) : KtFileFinding

internal class MissingAnythingElse(
    val rule: AnythingElseRule,
    val list: DeclarationListContext,
) : KtFileFinding

// matches: every declaration the line allows, in the order written; there are more of them than `max`.
internal class TooManyDeclarations(
    val entry: DeclarationListEntry,
    val list: DeclarationListContext,
    val max: Int,
    val matches: List<DeclarationFact>,
) : KtFileFinding

internal class UnexpectedImport(
    val import: ImportFact,
    val allowed: List<ImportRule>,
) : KtFileFinding

internal class ProhibitedImport(val import: ImportFact, val rule: ImportRule) : KtFileFinding

internal class UnexpectedPackage(
    val packageName: String?,
    val line: Int?,
    val allowed: List<PackageRule>,
    val firstRule: PackageRule?,
    val directoryPackage: String?,
) : KtFileFinding

internal class ProhibitedPackage(val packageName: String?, val line: Int?, val rule: PackageRule) : KtFileFinding

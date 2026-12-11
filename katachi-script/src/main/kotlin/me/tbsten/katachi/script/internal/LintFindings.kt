package me.tbsten.katachi.script.internal

import java.nio.file.Path

/** A group with this many Roles directly inside and no group in it is "flat" (KATACHI-461: was 8). */
internal const val FLAT_GROUP_ROLES = 6

/** This many Roles in one group starting or ending with the same word are listed as a candidate for a group of their own. */
internal const val SAME_WORD_ROLES = 3

/** [names] (Roles) that all start / end with the camel-case word [word]; [position] is "prefix" or "suffix". */
internal class SharedWord(val position: String, val word: String, val names: List<String>)

private val camelBoundary = Regex("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])")

private val TEST_SEGMENT = Regex("^(test|testSourceSet|androidTest|androidUnitTest|androidInstrumentedTest|[a-z][A-Za-z]*Test|testFixtures)$")
private val MAIN_SEGMENT = Regex("^(main|mainSourceSet|[a-z][A-Za-z]*Main)$")

/** What `lint` reports, one list per kind of finding; empty lists are not printed. */
internal class LintFindings(
    /** Roles that seem to hold files of different kinds, with why. */
    val warnings: List<Pair<LintRole, List<String>>>,
    /** Gradle files declared one by one in Roles without constraints. */
    val gradleHand: List<Pair<LintRole, String>>,
    /** Gradle files in Roles with constraints: (Role, file, kind label). */
    val gradleConstrained: Set<Triple<LintRole, String, String>>,
    val inlineConstraintRoles: List<LintRole>,
    val flatGroups: List<LintGroup>,
    val sameWordGroups: List<Pair<LintGroup, List<SharedWord>>>,
    /** (kind, name, (file, line)) of Roles and groups whose name starts lower-case. */
    val lowercaseNames: List<Triple<String, String, Pair<Path, Int>>>,
    val unsplitFiles: List<Pair<Path, List<Decl>>>,
    /** Roles that could be `documented = false`, with what they hold. */
    val documentedCandidates: List<Pair<LintRole, String>>,
) {
    fun isEmpty(): Boolean = warnings.isEmpty() && inlineConstraintRoles.isEmpty() && gradleHand.isEmpty() && gradleConstrained.isEmpty() &&
        flatGroups.isEmpty() && sameWordGroups.isEmpty() && lowercaseNames.isEmpty() && unsplitFiles.isEmpty() && documentedCandidates.isEmpty()
}

/** Runs every check of `lint` on [definition]; [prefs] (the check list's preferences) turns the group and file checks off. */
internal fun ScriptContext.findLintProblems(definition: LintDefinition, kinds: LintKinds, prefs: JMap): LintFindings {
    val roles = definition.roles
    val groups = definition.groups
    val warnings = mutableListOf<Pair<LintRole, List<String>>>()
    val gradleHand = mutableListOf<Pair<LintRole, String>>()
    val gradleConstrained = LinkedHashSet<Triple<LintRole, String, String>>()
    for (r in roles) {
        val reasons = mutableListOf<String>()
        val kindFiles = LinkedHashMap<String, MutableList<String>>()
        for (name in r.files) {
            val (label, gradle) = kinds.kindOf(name)
            if (label == null) continue
            kindFiles.getOrPut(label) { mutableListOf() } += name.substringAfterLast('/')
            // gradle() does not cover buildSrc and included builds, so it is not recommended under them.
            if (gradle && !kinds.inIncludedBuild(name)) {
                if (!r.hasConstraint) gradleHand += r to name else gradleConstrained += Triple(r, name, label)
            }
        }
        if (kindFiles.size >= 2) {
            reasons += pick(Messages.Lint.filesDifferentKindsShare) +
                kindFiles.entries.joinToString(" / ") { (label, names) -> pick(Messages.LintNaming.kindFiles(label, names.toSortedSet().joinToString(", "))) }
        }
        val dots = r.catchall.map { it.second.substringAfterLast('/') }.filter { it.startsWith(".") && it.length > 1 }.toSortedSet()
        if (dots.size >= 2) {
            reasons += pick(Messages.Lint.groupsPerToolConfig) + dots.joinToString(", ")
        }
        val segments = r.places.map { it.replace('\\', '/').split("/").toSet() }
        val hasTest = segments.any { s -> s.any { TEST_SEGMENT.matches(it) } }
        val hasMain = segments.any { s -> s.any { MAIN_SEGMENT.matches(it) } && s.none { TEST_SEGMENT.matches(it) } }
        if (hasTest && hasMain) reasons += pick(Messages.Lint.declaresMainTestFiles)
        if (reasons.isNotEmpty()) warnings += r to reasons
    }

    val nestedGroups = prefs["nestedGroups"] != "no"
    val oneRolePerFile = prefs["oneRolePerFile"] != "no"
    // Role and group names are UpperCamelCase, like katachi's own Gradle / Git groups (KATACHI-362).
    val lowercaseNames = (roles.map { Triple("Role", it.name, it.path to it.line) } + groups.map { Triple("group", it.name, it.path to it.line) })
        .filter { it.second.firstOrNull()?.isLowerCase() == true }
        .sortedWith(compareBy({ it.third.first.toString() }, { it.third.second }))
    return LintFindings(
        warnings = warnings,
        gradleHand = gradleHand,
        gradleConstrained = gradleConstrained,
        inlineConstraintRoles = roles.filter { it.inlineConstraints.isNotEmpty() },
        flatGroups = if (nestedGroups) groups.filter { it.directRoles >= FLAT_GROUP_ROLES && !it.hasGroup } else emptyList(),
        sameWordGroups = if (nestedGroups) groups.mapNotNull { g -> sharedWordRuns(g.roleNames).takeIf { it.isNotEmpty() }?.let { g to it } } else emptyList(),
        lowercaseNames = lowercaseNames,
        unsplitFiles = if (oneRolePerFile) {
            definition.decls.entries.sortedBy { it.key.toString() }.map { (path, ds) -> path to ds.sortedBy { it.line } }.filter { it.second.size >= 2 }
        } else {
            emptyList()
        },
        documentedCandidates = documentedCandidates(roles, kinds),
    )
}

private fun documentedCandidates(roles: List<LintRole>, kinds: LintKinds): List<Pair<LintRole, String>> {
    val candidates = mutableListOf<Pair<LintRole, String>>()
    for (r in roles) {
        if (r.documentedSomewhere) continue
        if (r.files.isNotEmpty()) {
            val labels = r.files.map { kinds.kindOf(it) }
            if (labels.all { (label, gradle) -> label != null && !gradle }) candidates += r to labels.mapNotNull { it.first }.toSortedSet().joinToString(", ")
        } else if (r.catchall.isNotEmpty() && r.catchall.all { it.first == "Ignore" }) {
            candidates += r to "ignore()"
        }
    }
    return candidates
}

/**
 * The words that [SAME_WORD_ROLES] or more of [roleNames] start or end with, a whole camel-case word at a time
 * (`FooTest` and `BarTest` share the suffix `Test`; `Testing` and `Test` do not share anything).
 * A name that is one word counts toward its own word (`Test` with `UnitTest` and `UiTest`).
 */
private fun sharedWordRuns(roleNames: List<String>): List<SharedWord> {
    if (roleNames.size < SAME_WORD_ROLES) return emptyList()
    val words = roleNames.distinct().associateWith { it.split(camelBoundary).filter(String::isNotEmpty) }
    fun runs(position: String, pick: (List<String>) -> String?) = words.entries
        .groupBy({ pick(it.value) }, { it.key })
        .filter { (word, names) -> word != null && names.size >= SAME_WORD_ROLES }
        .map { (word, names) -> SharedWord(position, word!!, names) }
    return runs("prefix") { it.firstOrNull() } + runs("suffix") { it.lastOrNull() }
}

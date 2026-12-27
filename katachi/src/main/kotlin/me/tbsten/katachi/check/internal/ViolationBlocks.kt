package me.tbsten.katachi.check.internal

import me.tbsten.katachi.check.*
import me.tbsten.katachi.internal.displayExistingPath
import me.tbsten.katachi.internal.displayPath

internal fun blockOf(violation: Violation, root: String?): List<String> = when (violation) {
    is UnexpectedFile -> unexpectedFileBlock(violation, root)
    is UnexpectedDirectory -> unexpectedDirectoryBlock(violation, root)
    is CaptureMismatch -> captureMismatchBlock(violation, root)
    is SymlinkMismatch -> symlinkMismatchBlock(violation, root)
    is MissingFile -> violation.symlink?.let { missingSymlinkBlock(violation, it, root) } ?: missingFileBlock(violation, root)
    is UncheckedFile -> uncheckedFileBlock(violation, root)
    is UncheckedDirectory -> uncheckedDirectoryBlock(violation, root)
    is UncheckedCheck -> uncheckedCheckBlock(violation, root)
    is UnsatisfiedFileConstraint -> unsatisfiedFileConstraintBlock(violation, root)
    is UncheckedFileConstraint -> uncheckedFileConstraintBlock(violation, root)
    is AmbiguousLayout -> ambiguousLayoutBlock(violation, root)
    is IgnoredLayout -> ignoredLayoutBlock(violation, root)
    is MissingDescription -> missingDescriptionBlock(violation, root)
    is StaleBaselineEntry -> staleBaselineEntryBlock(violation, root)
    // A violation from outside katachi. The block is the first line plus the values it states
    // about itself, and nothing else: katachi does not know what it means, so it writes no
    // sentence about it and never offers a way to fix it. Compile-time exhaustiveness is lost
    // the moment `Violation` stops being sealed; `ViolationBlockCoverageSpec` gets it back for
    // katachi's own violations by checking every one of them has a branch above this line.
    else -> foreignBlock(violation, root)
}

private fun unexpectedFileBlock(violation: UnexpectedFile, root: String?): List<String> = buildList {
    add("[${violation.label}] ${displayExistingPath(root, violation.path)}")
    add("${STEP}No role is defined for this file.")
    // Before the nearby locations: they only back the move, and moving does not help a file the OS writes.
    osWrittenFileLines(violation.path)?.let { lines ->
        addAll(lines)
        return@buildList
    }
    if (violation.nearby.isNotEmpty()) {
        // Inside the branch, not before it: with no nearby locations this and the blank line
        // before `How to fix:` would land back to back and open a two-line gap.
        add("")
        add("${STEP}Nearby locations:")
        val width = violation.nearby.maxOf { it.role.qualifiedName.length }
        for (location in violation.nearby) {
            val pattern = location.filePattern?.let { " ($it)" }.orEmpty()
            add("$STEP$STEP${location.role.qualifiedName.padEnd(width)} ${displayPath(root, location.directory)}/$pattern")
        }
    }
    add("")
    add("${STEP}How to fix:")
    if (violation.nearby.isNotEmpty()) {
        // The parentheses are only mentioned when a line has them: every location of an
        // `anyFile()` role takes any name, and there is nothing to match then.
        val named = violation.nearby.any { it.filePattern != null }
        add(
            "$STEP$STEP- Move it to one of the locations above" +
                if (named) ", with a name matching the pattern in parentheses" else "",
        )
    }
    add("$STEP$STEP- Delete it if it is not needed")
    add("$STEP$STEP- Add a new role for it:")
    addAll(fragment(roleSuggestionFor(violation.path, isDirectory = false, roleName = violation.suggestedRole)))
}

private fun unexpectedDirectoryBlock(violation: UnexpectedDirectory, root: String?): List<String> = buildList {
    add("[${violation.label}] ${displayExistingPath(root, violation.path)}")
    add("${STEP}No role is defined for this directory. Nothing below it was checked.")
    add("")
    add("${STEP}How to fix:")
    add("$STEP$STEP- Delete it if it is not needed")
    add("$STEP$STEP- Declare what belongs in it in the layout of an existing role")
    add("$STEP$STEP- Add a new role for it:")
    addAll(fragment(roleSuggestionFor(violation.path, isDirectory = true, roleName = violation.suggestedRole)))
}

private fun captureMismatchBlock(violation: CaptureMismatch, root: String?): List<String> = buildList {
    val failed = violation.occurrences.filter { it.expected != null && it.expected != it.value }
    val failedNames = failed.map { it.name }.distinct()
    add("[${violation.label}] ${displayExistingPath(root, violation.path)}")
    add(
        "${STEP}The file matches a pattern of role ${violation.role.qualifiedName}, but the levels named by " +
            "${failedNames.joinToString(", ") { "capture(\"$it\")" }} do not agree.",
    )
    add("${STEP}Pattern: ${violation.pattern}")
    for ((name, plain) in violation.occurrences.filter { it.transform == null }.groupBy { it.name }) {
        add("$STEP$name: ${plain.joinToString(", ") { occurrenceText(it) }}")
    }
    for (derived in violation.occurrences.filter { it.transform != null }) {
        val source = violation.occurrences.firstOrNull { it.name == derived.name && it.transform == null && it.expected == null }
        val from = source?.let { ", from ${it.name} = \"${it.value}\"" }.orEmpty()
        add("$STEP${derived.name}.${derived.transform}: ${occurrenceText(derived, from)}")
    }
    add("${STEP}Declared at: ${violation.declaredAt}")
    add("")
    add("${STEP}How to fix:")
    for (fix in violation.transformFixes()) {
        add("$STEP$STEP- In the layout at ${violation.declaredAt}, write capture(\"${fix.name}\").${fix.transform} at level ${fix.level + 1}")
    }
    val expectedPath = violation.expectedPath
    val held = failedNames.singleOrNull()?.let { name ->
        violation.occurrences.firstOrNull { it.name == name && it.transform == null && it.expected == null }?.value
    }
    val reads = if (held != null) "every level named ${failedNames.single()} reads \"$held\"" else "the levels named ${failedNames.joinToString(", ")} agree"
    if (expectedPath != null && !violation.movesIntoNonPackageDirectory()) {
        add("$STEP$STEP- Move it so that $reads:")
        add("$STEP$STEP$STEP$STEP${displayPath(root, expectedPath)}")
    } else if (expectedPath == null) {
        add("$STEP$STEP- Move it so that ${if (held != null) reads else "every level named ${failedNames.joinToString(", ")} reads the same value"}")
    }
    add("$STEP$STEP- Delete it if it is not needed")
    if (failed.any { it.transform == null }) {
        add("$STEP$STEP- If the two levels may differ, give them different names in the layout at ${violation.declaredAt}")
    }
    for (transform in failed.mapNotNull { it.transform }.distinct()) {
        add("$STEP$STEP- If the file name need not follow the directory, drop .$transform at ${violation.declaredAt}")
    }
}

private fun occurrenceText(occurrence: CaptureOccurrence, from: String = ""): String {
    val expected = occurrence.expected
    val held = if (expected != null && expected != occurrence.value) " (expected \"$expected\"$from)" else ""
    // 1-based, as `katachiTemplates` counts levels.
    return "\"${occurrence.value}\" at level ${occurrence.level + 1}$held"
}

private fun missingFileBlock(violation: MissingFile, root: String?): List<String> = buildList {
    add("[${violation.label}] ${displayPath(root, violation.path)}")
    // Neutral on purpose: a new module fails this way once, whichever of the declaration and
    // the file is written first, and being told the definition is wrong would be misleading.
    val leftOut = violation.leftOutBy
    if (leftOut != null) {
        add("${STEP}The file is on the disk, but the check does not see it: ${leftOutReason(leftOut)}")
    } else {
        add("${STEP}No file has been created yet for role ${violation.role.qualifiedName}.")
    }
    add("${STEP}Declared at: ${violation.declaredAt}")
    add("")
    add("${STEP}How to fix:")
    if (leftOut == MissingFile.LeftOutBy.GitIgnore) {
        add("$STEP$STEP- Stop git from ignoring it, for example `!${displayPath(root, violation.path)}` in .gitignore (`git check-ignore -v <file>` names the rule), and keep it tracked")
        add("$STEP$STEP- Or set `files = wholeTree()` in `architecture { }` to check every file on disk instead")
    } else if (leftOut == MissingFile.LeftOutBy.FileSelection) {
        add("$STEP$STEP- Change the `files = …` selection so that it shows this file, or remove the declaration at ${violation.declaredAt}")
    } else if (GRADLE_WRAPPER_ROLE.containsMatchIn(violation.role.qualifiedName)) {
        // The declaration is the gradle() line itself, so "remove it" would drop every Gradle role.
        add("$STEP$STEP- Run `gradle wrapper` to write the wrapper files, and commit all of them")
        add("$STEP$STEP- If the build has no wrapper, or only part of one, write gradle(requireWrapper = false) at ${violation.declaredAt}")
    } else {
        add("$STEP$STEP- If it is not implemented yet, this error is expected")
        add("$STEP$STEP- If it is no longer needed, remove the declaration at ${violation.declaredAt}")
    }
}

private fun leftOutReason(leftOut: MissingFile.LeftOutBy): String = when (leftOut) {
    MissingFile.LeftOutBy.GitIgnore ->
        "`files = gitTracked()` (the default) leaves out the files git ignores, by a .gitignore rule that may belong to a repository around this project."
    MissingFile.LeftOutBy.FileSelection -> "the `files = …` selection of the definition leaves it out."
}

/** The roles `gradle()` declares for the four wrapper files, wherever `gradle()` is written. */
private val GRADLE_WRAPPER_ROLE = Regex("""(^|\.)Gradle\.GradleWrapper\.""")

private fun uncheckedFileBlock(violation: UncheckedFile, root: String?): List<String> = listOf(
    "[${violation.label}] ${displayExistingPath(root, violation.path)}",
    "${STEP}Katachi failed while checking this file, so nothing is known about it.",
    *causeLines(violation.cause).toTypedArray(),
    "",
    "${STEP}How to fix:",
    "$STEP$STEP- Check that the file is readable, then run the check again",
    "$STEP$STEP- If it is, report this at https://github.com/TBSten/katachi/issues with the cause above",
)

private fun uncheckedDirectoryBlock(violation: UncheckedDirectory, root: String?): List<String> = listOf(
    "[${violation.label}] ${displayExistingPath(root, violation.path)}",
    when (violation.reason) {
        UncheckedDirectoryReason.NotWalked ->
            "${STEP}Katachi failed while checking this directory. Nothing below it was checked."

        UncheckedDirectoryReason.ModulesNotDiscovered ->
            "${STEP}Katachi failed while looking for modules here, so gradle() may have declared " +
                    "the build scripts of fewer modules than the project has."
    },
    *causeLines(violation.cause).toTypedArray(),
    "",
    "${STEP}How to fix:",
    "$STEP$STEP- Check that the directory is readable, then run the check again",
    "$STEP$STEP- If it is, report this at https://github.com/TBSten/katachi/issues with the cause above",
)

private fun uncheckedCheckBlock(violation: UncheckedCheck, root: String?): List<String> = listOf(
    "[${violation.label}] ${displayExistingPath(root, violation.path)}",
    "${STEP}Katachi failed while running ${violation.check}, so nothing it would have reported is known.",
    *causeLines(violation.cause).toTypedArray(),
    "",
    "${STEP}How to fix:",
    "$STEP$STEP- Read the cause above and fix the check, or stop passing it to assert()",
    "$STEP$STEP- Report it at https://github.com/TBSten/katachi/issues if the check is one of katachi's",
)

private fun foreignBlock(violation: Violation, root: String?): List<String> = buildList {
    // A blank path has nothing to resolve: `<empty>` stays the marker it is rather than
    // turning into a URI of a file named `<empty>`.
    val path = violation.path.takeIf { it.isNotBlank() }?.let { displayPath(root, oneLine(it)) }
    add("[${oneLine(violation.label)}] ${path ?: oneLine(violation.path)}")
    for (detail in violation.details) add("$STEP${oneLine(detail.label)}: ${oneLine(detail.value)}")
}

private fun fragment(lines: List<String>): List<String> = lines.map { "$STEP$STEP$STEP$STEP$it" }

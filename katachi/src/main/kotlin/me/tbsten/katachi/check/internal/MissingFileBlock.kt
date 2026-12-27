package me.tbsten.katachi.check.internal

import me.tbsten.katachi.check.MissingFile
import me.tbsten.katachi.internal.displayPath

internal fun missingFileBlock(violation: MissingFile, root: String?): List<String> = buildList {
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

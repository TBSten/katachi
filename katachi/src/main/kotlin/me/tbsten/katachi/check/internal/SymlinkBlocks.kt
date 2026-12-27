package me.tbsten.katachi.check.internal

import me.tbsten.katachi.check.MissingFile
import me.tbsten.katachi.check.SymlinkMismatch
import me.tbsten.katachi.check.SymlinkMismatchFound
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.internal.SymlinkDeclaration
import me.tbsten.katachi.internal.displayExistingPath
import me.tbsten.katachi.internal.displayPath

internal fun symlinkMismatchBlock(violation: SymlinkMismatch, root: String?): List<String> = buildList {
    add("[${violation.label}] ${displayExistingPath(root, violation.path)}")
    add("${STEP}Role ${violation.role.qualifiedName} declares a symbolic link here, but ${violation.found.sentence}.")
    violation.actualTarget?.let { add("${STEP}Points to: ${displayExistingPath(root, it)}") }
    // A broken link points where it should, so the line above has said it already.
    violation.expectedTarget?.takeIf { violation.found != SymlinkMismatchFound.BrokenLink }
        ?.let { add("${STEP}Expected target: ${displayPath(root, it)}") }
    add("${STEP}Declared at: ${violation.declaredAt}")
    add("")
    add("${STEP}How to fix:")
    for (fix in violation.fixes()) add("$STEP$STEP- $fix")
}

private val SymlinkMismatchFound.sentence: String
    get() = when (this) {
        SymlinkMismatchFound.PlainFile -> "this is a plain file"
        SymlinkMismatchFound.Directory -> "this is a directory"
        SymlinkMismatchFound.BrokenLink -> "nothing exists where the link points"
        SymlinkMismatchFound.OtherTarget -> "the link points to another place"
    }

private fun SymlinkMismatch.fixes(): List<String> = when (found) {
    SymlinkMismatchFound.PlainFile -> listOf(
        "Replace it with ${linkTo(expectedTarget)}",
        "If git wrote it in place of the link (on Windows, unless core.symlinks is true), run " +
            "`git config core.symlinks true` and check it out again",
        "If it need not be a link, write file() in place of symlink() at $declaredAt",
    )

    SymlinkMismatchFound.Directory -> listOf(
        "Replace it with ${linkTo(expectedTarget)}",
        "If it need not be a link, declare what belongs in the directory in place of symlink() at $declaredAt",
    )

    SymlinkMismatchFound.BrokenLink -> listOf(
        "Restore what the link points to",
        "If that has moved, point the link to the new place" +
            if (expectedTarget == null) "" else ", and write the new place in symlink(to = ...) at $declaredAt",
        "Delete the link if it is not needed",
    )

    SymlinkMismatchFound.OtherTarget -> listOf(
        "Replace it with ${linkTo(expectedTarget)}",
        "If it points to the right place, write symlink(to = \"$actualTarget\") at $declaredAt",
    )
}

private fun SymlinkMismatch.linkTo(target: String?): String = symbolicLinkTo(target, path)

internal fun missingSymlinkBlock(violation: MissingFile, link: SymlinkDeclaration, root: String?): List<String> = buildList {
    add("[${violation.label}] ${displayPath(root, violation.path)}")
    add("${STEP}No symbolic link has been created yet for role ${violation.role.qualifiedName}.")
    link.target?.let { add("${STEP}Expected target: ${displayPath(root, it)}") }
    add("${STEP}Declared at: ${violation.declaredAt}")
    add("")
    add("${STEP}How to fix:")
    add("$STEP$STEP- Create ${symbolicLinkTo(link.target, violation.path)}")
    add("$STEP$STEP- If it is no longer needed, remove the declaration at ${violation.declaredAt}")
}

private fun symbolicLinkTo(target: String?, path: String): String =
    if (target == null) "a symbolic link" else "a symbolic link whose target is ${linkTextFor(target, path)}"

// `to` is written from the project root, but a link is read from its own directory.
private fun linkTextFor(target: String, path: String): String {
    if (FsPath.of(target).isAbsolute) return target
    val from = path.split('/').dropLast(1)
    val to = target.split('/', '\\').filterNot { it.isEmpty() || it == "." }
    val shared = from.zip(to).takeWhile { (a, b) -> a == b }.size
    return (List(from.size - shared) { ".." } + to.drop(shared)).joinToString("/").ifEmpty { "." }
}

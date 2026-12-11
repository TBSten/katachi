package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintAllowedList
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintFix
import me.tbsten.katachi.dsl.FileConstraintReason

private fun removeImportFixes(site: DeclarationSite, code: String, allowing: Boolean): List<FileConstraintFix> = listOf(
    FileConstraintFix("Remove the import and receive what it needs from outside"),
    if (allowing) allowItFix(site, code) else exceptFixWithCode("If this import is fine, exclude it from the prohibited line at $site:", code),
)

internal fun unexpectedImportFailure(
    finding: UnexpectedImport,
    path: String,
    site: DeclarationSite,
    nothingWritten: Boolean,
    opening: Boolean,
): FileConstraintFailure {
    val import = finding.import.path
    val reason = if (finding.allowed.isEmpty()) {
        "ktFileContent { } allows no import here"
    } else {
        "not in the allowed imports (${finding.allowed.joinToString(", ") { it.path.written }})"
    }
    return FileConstraintFailure(
        file = path,
        declaration = "import $import",
        line = finding.import.line,
        reasons = listOf(FileConstraintReason(NOT_ALLOWED_HEADING, reason)),
        howToFix = listOfNotNull(
            when {
                !opening -> null
                nothingWritten -> FileConstraintFix(
                    "No import line is written, so every import is rejected. To allow any import, add at $site:",
                    code = listOf("`import`(\"**\")"),
                )
                finding.allowed.isEmpty() -> onlyNotLinesFix("imports", site, "`import`(\"**\")")
                else -> null
            },
        ) + removeImportFixes(site, "`import`(${kotlinString(import)})", allowing = true),
        ruleDeclaredAt = site,
    )
}

internal fun prohibitedImportFailure(finding: ProhibitedImport, path: String): FileConstraintFailure {
    val import = finding.import.path
    return FileConstraintFailure(
        file = path,
        declaration = "import $import",
        line = finding.import.line,
        reasons = listOf(
            FileConstraintReason(NOT_ALLOWED_HEADING, "import $import"),
            FileConstraintReason("Prohibited by", renderImport(finding.rule)),
        ),
        howToFix = removeImportFixes(finding.rule.declaredAt, ".except(${kotlinString(import)})", allowing = false),
        ruleDeclaredAt = finding.rule.declaredAt,
    )
}

internal fun unexpectedPackageFailure(finding: UnexpectedPackage, path: String, blockSite: DeclarationSite): FileConstraintFailure {
    val packageName = finding.packageName
    if (finding.firstRule == null && packageName != null) {
        return undeclaredPackageFailure(packageName, finding.line, path, blockSite, finding.directoryPackage)
    }
    val ruleSite = finding.firstRule?.declaredAt ?: blockSite
    val directoryPackage = finding.directoryPackage?.takeIf { it.isNotEmpty() }
    val hasMatchingDirectory = finding.allowed.any { it.target == PackageTarget.MatchingDirectory }
    return FileConstraintFailure(
        file = path,
        declaration = packageName?.let { "package $it" } ?: "package (none)",
        line = finding.line,
        reasons = listOf(FileConstraintReason(NOT_ALLOWED_HEADING, packageName?.let { "package $it" } ?: "the file declares no package")),
        allowed = FileConstraintAllowedList("Allowed here", finding.allowed.map { renderPackage(it, directoryPackage) }),
        howToFix = buildList {
            if (finding.allowed.isEmpty()) add(onlyNotLinesFix("packages", ruleSite, "`package`(\"**\")"))
            add(FileConstraintFix(if (packageName == null) "Declare a package allowed above" else "Change the package to one allowed above"))
            if (hasMatchingDirectory && packageName != null) add(FileConstraintFix("Or move the file to the directory its package names"))
            if (!hasMatchingDirectory && packageName != null && packageName == finding.directoryPackage) add(matchingDirectoryFix(ruleSite))
        },
        ruleDeclaredAt = ruleSite,
    )
}

private fun undeclaredPackageFailure(
    packageName: String,
    line: Int?,
    path: String,
    site: DeclarationSite,
    directoryPackage: String?,
): FileConstraintFailure = FileConstraintFailure(
    file = path,
    declaration = "package $packageName",
    line = line,
    reasons = listOf(FileConstraintReason(NOT_ALLOWED_HEADING, "package $packageName")),
    allowed = FileConstraintAllowedList("Allowed here", emptyList()),
    howToFix = listOfNotNull(
        FileConstraintFix(
            "No package line is written, so no package may be declared. To allow any package, add at $site:",
            code = listOf("`package`(\"**\")"),
        ),
        allowItFix(site, "`package`(${kotlinString(packageName)})"),
        matchingDirectoryFix(site).takeIf { packageName == directoryPackage },
    ),
    ruleDeclaredAt = site,
)

private fun matchingDirectoryFix(site: DeclarationSite): FileConstraintFix =
    FileConstraintFix("Or allow the package each file's directory names, at $site:", code = listOf("`package`(matchingDirectory)"))

internal fun prohibitedPackageFailure(finding: ProhibitedPackage, path: String): FileConstraintFailure {
    val packageName = finding.packageName
    return FileConstraintFailure(
        file = path,
        declaration = packageName?.let { "package $it" } ?: "package (none)",
        line = finding.line,
        reasons = listOf(
            FileConstraintReason(NOT_ALLOWED_HEADING, packageName?.let { "package $it" } ?: "the file declares no package"),
            FileConstraintReason("Prohibited by", renderPackage(finding.rule)),
        ),
        howToFix = if (packageName == null) {
            listOf(FileConstraintFix("Declare a package the prohibited line does not match"))
        } else {
            listOf(
                FileConstraintFix("Change the package"),
                exceptFix("If this package is fine, exclude it from the prohibited line at ${finding.rule.declaredAt}:", packageName),
            )
        },
        ruleDeclaredAt = finding.rule.declaredAt,
    )
}

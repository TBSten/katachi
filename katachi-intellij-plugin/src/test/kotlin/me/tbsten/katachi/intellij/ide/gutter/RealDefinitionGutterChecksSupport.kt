package me.tbsten.katachi.intellij.ide.gutter

import me.tbsten.katachi.intellij.ide.gutter.annotator.DrawnAnnotation
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.MatchOutcome
import me.tbsten.katachi.intellij.model.RoleFileDeclarations
import java.nio.file.Files

/**
 * What [RealDefinitionGutterTest] checks of each golden block against the definition and the sample's own sources: the line a
 * role or a rule was declared at, the other files the menu lists, and that every declaration has its ◆.
 */
internal class GutterGoldenChecks(private val service: LookupDefinitionService) {
    /** The line a role was declared at: it must be a `.role {` line, or the call (`gradle()`, `gradle { }`) of the preset that made the role, in the file the definition names. */
    fun roleLine(site: DeclarationSiteRef, problems: MutableList<String>, where: String, role: String): String {
        val path = service.fileOf(site)
        val text = path?.let { Files.readAllLines(it).getOrNull(site.line - 1) }
        if (text == null) {
            problems += "$where: $role is declared at ${site.fileName}:${site.line}, which is not a line of a single file under the test sources"
            return "(not found)"
        }
        // Written by hand it is the `"Name".role {` line; a role a preset makes (`gradle()`) is declared at the line that calls the preset.
        val preset = role.substringBefore('.').lowercase()
        if ("role" !in text && !Regex("""\b${Regex.escape(preset)}\s*[({]""").containsMatchIn(text.lowercase())) problems += "$where: $role is declared at ${site.fileName}:${site.line}, which neither says role nor calls $preset: ${text.trim()}"
        return text.trim()
    }

    /**
     * The other files of a role as the menu lists them must be the role's other `matchedFiles`, by name, with the count in the row that
     * opens the list; the list is cut where the menu says "… and N more", and a role with no other file has no such row.
     */
    fun checkSiblings(relative: String, rows: List<String>, problems: MutableList<String>) {
        val definition = service.definitions.single().definition ?: return
        rows.forEachIndexed { index, heading ->
            val roleName = ROLE_HEADING.find(heading)?.groupValues?.get(1) ?: return@forEachIndexed
            val section = rows.drop(index + 1).takeWhile { !it.startsWith("== ") }
            val opener = section.indexOfFirst { SIBLINGS_ROW.matches(it) }
            val declaredCount = section.getOrNull(opener)?.let { SIBLINGS_ROW.matchEntire(it)?.groupValues?.get(1)?.toInt() } ?: 0
            val role = definition.roles.single { it.qualifiedName == roleName }
            val others = role.layout.flatMap { it.matchedFiles }.distinct().filter { it != relative }
            if (declaredCount != others.size) problems += "$relative: the menu says $declaredCount other files of $roleName, the definition has ${others.size}"
            val inside = if (opener < 0) emptyList() else section.drop(opener + 1).takeWhile { it.startsWith("  ") }.map { it.trimStart() }
            val more = inside.firstNotNullOfOrNull { MORE_ROW.matchEntire(it)?.groupValues?.get(1)?.toInt() } ?: 0
            val listed = inside.filterNot { it.startsWith("(disabled)") }.map { it.substringBefore(" | ") }
            val names = others.map { it.substringAfterLast('/') }
            if (!listed.all { it in names }) problems += "$relative: the menu lists ${listed - names.toSet()} as other files of $roleName, which are not in its matchedFiles"
            if (listed.size + more != others.size) problems += "$relative: the menu lists ${listed.size} (+$more more) of ${others.size} other files of $roleName"
        }
    }

    /**
     * When one role's `ktFileContent { }` restricts the declarations, every declaration the definition lists has a ◆ on the line its name
     * is written on (the definition's own line may be the annotation or the KDoc above it), in the order of the file.
     */
    fun checkDeclarationsBound(
        relative: String,
        source: String,
        explanations: List<RoleFileDeclarations>,
        markLines: List<Int>,
        problems: MutableList<String>,
    ) {
        val declarations = explanations.singleOrNull()?.declarations?.takeIf { it.declarationsChecked }?.declarations ?: return
        val sourceLines = source.lines()
        val sorted = declarations.sortedBy { it.line }
        if (sorted.size != markLines.size) {
            problems += "$relative: the definition explains ${sorted.size} declarations (${sorted.map { it.name }}), the gutter draws ${markLines.size} ◆ (lines $markLines)"
            return
        }
        sorted.zip(markLines).forEach { (declaration, line) ->
            val text = sourceLines.getOrNull(line - 1).orEmpty()
            if (!Regex("""\b${Regex.escape(declaration.name)}\b""").containsMatchIn(text) || line < declaration.line) {
                problems += "$relative: the ◆ of ${declaration.name} (the definition says line ${declaration.line}) is on line $line: ${text.trim()}"
            }
        }
    }

    fun describeRoles(names: List<String>, outcome: MatchOutcome?): String = when {
        names.isNotEmpty() -> names.joinToString(", ")
        outcome == null -> "(not under the definition)"
        else -> "(none) ${outcome::class.simpleName}"
    }

    /** The text of the line [site] names, and whether it is written inside a `ktFileContent { }` block (otherwise a problem). */
    fun ruleLine(site: DeclarationSiteRef, problems: MutableList<String>, where: String): String {
        val path = service.fileOf(site)
        if (path == null) {
            problems += "$where: ${site.fileName}:${site.line} names no single file under the test sources"
            return "(not found)"
        }
        val lines = Files.readAllLines(path)
        val text = lines.getOrNull(site.line - 1)
        if (text == null) {
            problems += "$where: ${site.fileName} has no line ${site.line}"
            return "(no such line)"
        }
        if (!isInsideKtFileContent(lines, site.line - 1)) problems += "$where: ${site.fileName}:${site.line} is not inside a ktFileContent block: ${text.trim()}"
        return text.trim()
    }

    /** Walks up through the lines that enclose [index] (smaller indent, closing braces and comments skipped) looking for the `ktFileContent {` line. */
    private fun isInsideKtFileContent(lines: List<String>, index: Int): Boolean {
        var indent = indentOf(lines[index])
        for (j in index - 1 downTo 0) {
            val trimmed = lines[j].trim()
            if (trimmed.isEmpty() || trimmed.startsWith("//") || trimmed.startsWith("}")) continue
            if (indentOf(lines[j]) < indent) {
                if (trimmed.startsWith("ktFileContent") || trimmed.contains(".ktFileContent {")) return true
                indent = indentOf(lines[j])
            }
        }
        return false
    }

    private fun indentOf(line: String): Int = line.length - line.trimStart().length

    /** One annotation the daemon drew, with the line of the rule its message names. */
    fun describe(annotation: DrawnAnnotation): String {
        val where = annotation.line?.let { "$it | ${annotation.severity.name} | underline `${annotation.text}`" } ?: "file | ${annotation.severity.name} | banner over the whole file"
        val first = annotation.description.lineSequence().first()
        return buildString {
            append(where).append(" | ").append(first)
            // The rule the message names must be a real line of the sample (here the constraint's own line).
            DECLARED_AT.find(first)?.let { match ->
                val site = DeclarationSiteRef(match.groupValues[1], match.groupValues[2].toInt())
                append("\n    rule at ${site.fileName}:${site.line} | ${service.fileOf(site)?.let { Files.readAllLines(it).getOrNull(site.line - 1)?.trim() } ?: "(not found)"}")
            }
            annotation.fixes.forEach { append("\n    fix | ").append(it) }
        }
    }

    private companion object {
        val ROLE_HEADING = Regex("""^== Role: (\S+)""")
        val SIBLINGS_ROW = Regex("""Open another file of the role \((\d+)\) >""")
        val MORE_ROW = Regex("""\(disabled\) … and (\d+) more""")
        val DECLARED_AT = Regex("""declared at ([\w.\-]+\.kt):(\d+)""")
    }
}

/** A text golden under `src/test/resources`: compared, or written when `-Dkatachi.gutter.golden.update=true` reached the test JVM. */
internal object GoldenFile {
    const val UPDATE_PROPERTY: String = "katachi.gutter.golden.update"

    fun verify(golden: java.io.File, actual: String, actualCopy: String) {
        if (System.getProperty(UPDATE_PROPERTY) == "true") {
            golden.parentFile.mkdirs()
            golden.writeText(actual)
            return
        }
        if (!golden.isFile) throw AssertionError("${golden.path} does not exist. Write it with -D$UPDATE_PROPERTY=true and read it before it goes in.")
        val expected = golden.readText()
        if (expected == actual) return
        val copy = java.io.File(actualCopy).also { it.parentFile.mkdirs() }
        copy.writeText(actual)
        val expectedLines = expected.lines()
        val actualLines = actual.lines()
        val first = (0 until maxOf(expectedLines.size, actualLines.size)).first { expectedLines.getOrNull(it) != actualLines.getOrNull(it) }
        throw AssertionError(
            "${golden.path} differs from the actual text, first at line ${first + 1}:\n" +
                "  golden: ${expectedLines.getOrNull(first)}\n  actual: ${actualLines.getOrNull(first)}\n" +
                "The whole text is in ${copy.path}; if the change is wanted, write the golden with -D$UPDATE_PROPERTY=true and read the diff.",
        )
    }
}

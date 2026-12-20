package me.tbsten.katachi.script.internal

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.streams.asSequence

/** A Role written in the definition directory, with the file it was declared in. */
internal class LintRole(
    val role: DefinedRole,
    val path: Path,
    val line: Int,
    val documentedSomewhere: Boolean,
    /** Constraints written inside the Role's braces, read from the source (the JSON cannot tell them apart). */
    val inlineConstraints: List<InlineConstraint>,
) {
    val name: String get() = role.name

    /** Files the layout declares one by one, synthetic lines of a `module { }` block left out. */
    val files: List<String> = role.layout.filter { it.kind == "File" && !it.synthetic }.map { it.path }

    /** `anyFile()` and `ignore()` lines, each with the directory it covers. */
    val catchall: List<Pair<String, String>> = role.layout.filter { (it.kind == "AnyFile" || it.kind == "Ignore") && !it.synthetic }.map { it.kind to it.path }

    val places: List<String> = files + catchall.map { it.second }
    val hasConstraint: Boolean get() = role.constraints > 0
}

internal class LintGroup(val group: DefinedGroup, val path: Path, val line: Int, val roleNames: List<String>, val hasGroup: Boolean) {
    val name: String get() = group.name
    val directRoles: Int get() = roleNames.size
}

internal class Decl(val kind: String, val name: String, val line: Int)

/** The Roles and groups of the definition directory, and the katachiDefinition borrows of every definition file. */
internal class LintDefinition(
    val roles: List<LintRole>,
    val groups: List<LintGroup>,
    /** Every `katachiDefinition` member borrowed one by one, with the file it is in. */
    val borrowSites: List<Pair<Path, DefinitionBorrow>>,
) {
    /** The Roles and groups declared in each file. */
    val decls: Map<Path, List<Decl>>
        get() = (roles.map { it.path to Decl("Role", it.name, it.line) } + groups.map { it.path to Decl("group", it.name, it.line) })
            .groupBy({ it.first }, { it.second })

    /** All four roles of katachiDefinition borrowed one by one anywhere in the project: katachiDefinition(...) says the same in one call. */
    val borrowsOneByOne: Boolean
        get() = BORROWED_DEFINITION_ROLES.all { member -> borrowSites.any { it.second.member == member } }
}

/** Evaluates the definition with Gradle and pairs its Roles and groups with the files of [definitionDir] they were declared in. */
internal fun ScriptContext.readLintDefinition(projectRoot: Path, module: ModuleDir, definitionDir: Path): LintDefinition {
    val model = evaluateDefinition(projectRoot, module)
    val definitionFiles = Files.walk(definitionDir).use { stream ->
        stream.asSequence().filter { it.isRegularFile() && it.name.endsWith(".kt") }
            .sortedWith(compareBy({ it.parent.toString() }, { it.name })).toList()
    }
    // The JSON keeps the file name only; a Role whose file is not in the definition directory is not the user's to fix here.
    val sources = LinkedHashMap<String, Path>()
    definitionFiles.forEach { sources.putIfAbsent(it.name, it) }
    val groupsByPath = model.groups.associateBy { it.path }
    fun documentedSomewhere(role: DefinedRole): Boolean =
        role.documented != null || (1..role.groupPath.size).any { groupsByPath[role.groupPath.take(it)]?.documented != null }

    // Every definition file is parsed once, with one parser: the Role calls for the inline constraints, and
    // the katachiDefinition borrows for the whole project (KATACHI-491).
    val parsedByFile: Map<Path, ParsedDefinition> = definitionFiles
        .zip(parseDefinitions(definitionFiles.map { it.name to String(Files.readAllBytes(it), Charsets.UTF_8) }))
        .toMap()
    fun inlineConstraintsOf(role: DefinedRole, path: Path, line: Int): List<InlineConstraint> {
        val calls = parsedByFile[path]?.roleCalls.orEmpty()
        // The JSON's line is the one the Role call was on; fall back to a name that is the only one in the file.
        val call = calls.firstOrNull { it.line == line } ?: calls.filter { it.name == role.name }.singleOrNull()
        return call?.inlineConstraints.orEmpty()
    }
    // katachiDefinition(...) declares its Roles and group at the line of the call: they are katachi's, like gradle()'s.
    fun byDefinitionCall(path: Path, line: Int): Boolean = parsedByFile[path]?.definitionCalls.orEmpty().any { line in it }
    val roles = model.roles.filterNot { it.declaredByGradle }.mapNotNull { role ->
        val site = role.declaredAt ?: return@mapNotNull null
        val path = sources[site.fileName] ?: return@mapNotNull null
        if (byDefinitionCall(path, site.line)) return@mapNotNull null
        LintRole(role, path, site.line, documentedSomewhere(role), inlineConstraintsOf(role, path, site.line))
    }.sortedWith(compareBy({ it.path.toString() }, { it.line }))
    val groups = model.groups.filterNot { it.declaredByGradle }.mapNotNull { group ->
        val site = group.declaredAt ?: return@mapNotNull null
        val path = sources[site.fileName] ?: return@mapNotNull null
        if (byDefinitionCall(path, site.line)) return@mapNotNull null
        val roleNames = model.roles.filter { it.groupPath == group.path }.map { it.name }
        val hasGroup = model.groups.any { it.path.size == group.path.size + 1 && it.path.take(group.path.size) == group.path }
        LintGroup(group, path, site.line, roleNames, hasGroup)
    }.sortedWith(compareBy({ it.path.toString() }, { it.line }))
    val borrowSites = definitionFiles.flatMap { path -> parsedByFile[path]?.borrows.orEmpty().map { path to it } }
    return LintDefinition(roles, groups, borrowSites)
}

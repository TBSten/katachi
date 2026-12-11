package me.tbsten.katachi.intellij.ide.mcp

import com.intellij.openapi.vfs.LocalFileSystem
import me.tbsten.katachi.intellij.ide.definition.DefinitionModelService
import me.tbsten.katachi.intellij.ide.sdkCall
import me.tbsten.katachi.intellij.model.DefinitionSnapshot
import me.tbsten.katachi.intellij.model.FileRoles
import me.tbsten.katachi.intellij.model.ViolationsState
import java.nio.file.InvalidPathException
import java.nio.file.Path

// How the katachi MCP tools read their arguments: a module as a Gradle path, a file path against the project roots.

/** `arch` and `:arch` both name the module `:arch`. */
internal fun gradlePathOf(module: String): String = if (module.startsWith(":")) module else ":$module"

/** The definitions the MCP tools answer from, with why they may be out of date. */
internal class LoadedAnswer(val service: DefinitionModelService, val definitions: List<DefinitionSnapshot>, val staleReason: String?) {
    /** The definition of [module]; every definition when it is null. */
    fun select(module: String?): List<DefinitionSnapshot> {
        if (module == null) return definitions
        val gradlePath = gradlePathOf(module)
        return definitions.filter { it.module.gradlePath == gradlePath }
            .ifEmpty { throw KatachiMcpToolException.UnknownModule(gradlePath, definitions.map { it.module.gradlePath }) }
    }
}

/** [path] itself when absolute, else [path] under each project root a definition knows, then under [projectBase]. */
internal fun candidatesOf(path: String, definitions: List<DefinitionSnapshot>, projectBase: Path?): List<Path> {
    val given = try {
        Path.of(path)
    } catch (_: InvalidPathException) {
        throw KatachiMcpToolException.PathNotCovered(path)
    }
    if (given.isAbsolute) return listOf(given.normalize())
    val roots = definitions.mapNotNull { it.definition?.projectRoot } + definitions.map { it.module.linkedRootPath } + listOfNotNull(projectBase)
    return roots.distinct().map { it.resolve(given).normalize() }
}

/** The Roles of the first of [candidates] the definition covers. */
internal fun rolesOf(service: DefinitionModelService, candidates: List<Path>): FileRoles? =
    candidates.firstNotNullOfOrNull { candidate ->
        val file = sdkCall("find $candidate in the VFS") { LocalFileSystem.getInstance().findFileByNioFile(candidate) }.getOrNull()
        if (file != null) service.forFile(file) else service.forPath(candidate)
    }

/** The name of the state in the answer of `violations`. */
internal val ViolationsState.jsonName: String
    get() = when (this) {
        ViolationsState.NotRun -> "notRun"
        is ViolationsState.Ready -> "ready"
        is ViolationsState.Unreadable -> "unreadable"
    }

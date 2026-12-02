package me.tbsten.katachi.script.internal

import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.name

/**
 * `meta.projectRoot` of the check list, or the current directory. When the current directory is in another
 * work tree of the same repository, the same place in that work tree: the recorded one would check files
 * the change never touched and pass (KATACHI-354). When the working directory found below the current directory
 * is not in the recorded project, the project was copied or moved along with it: the project that holds it, for the
 * same reason (KATACHI-420).
 */
internal fun ScriptContext.projectRoot(): Path {
    val workdir = foundWorkdir() ?: return cwd
    val checkList = workdir.path.resolve(CHECK_LIST_FILE)
    val recorded = checklistMeta(checkList, "projectRoot")
    if (recorded.isEmpty()) return cwd
    val root = resolve(recorded)
    sameRepositoryCounterpart(root, cwd)?.let { counterpart ->
        warnOnce(Messages.Workdir.projectRootInOtherWorkTree(fileUri(root), fileUri(counterpart)))
        return counterpart
    }
    // KATACHI_WORKDIR may name a working directory kept outside the project.
    if (workdir.configured) return root
    val holder = projectHoldingMovedWorkdir(workdir.path, root, checklistMeta(checkList, "workdir")) ?: return root
    warnOnce(Messages.Workdir.projectRootNotHoldingWorkdir(fileUri(root), fileUri(workdir.path), fileUri(holder)))
    return holder
}

/**
 * The project that holds [workdir] when that is not [root], the recorded project root; null when [workdir] is in place.
 * [recordedWorkdir] is `meta.workdir`, the working directory relative to the project root, which a copy keeps: the
 * project is [workdir] without it. Without it, the current directory, above [workdir] as the lookup found it.
 */
private fun ScriptContext.projectHoldingMovedWorkdir(workdir: Path, root: Path, recordedWorkdir: String): Path? {
    val here = workdir.realOrSelf()
    val there = root.realOrSelf()
    val relative = recordedWorkdir.takeIf { it.isNotEmpty() }?.let { runCatching { Path.of(it) }.getOrNull() }?.takeIf { !it.isAbsolute }
    if (relative != null && there.resolve(relative).normalize() == here) return null
    val inside = relative?.normalize()?.takeIf { it.nameCount > 0 && !it.startsWith("..") && here.endsWith(it) }
    val holder = when {
        inside != null -> generateSequence(here) { it.parent }.elementAtOrNull(inside.nameCount) ?: return null
        here.startsWith(there) -> return null
        else -> cwd
    }
    return holder.takeIf { it.realOrSelf() != there }
}

/** `<project root>/<module dir>/src/test/kotlin`. The kit's `definition_dir`. */
internal fun ScriptContext.definitionDir(module: ModuleDir): Path = projectRoot().resolve(module.dir).resolve("src/test/kotlin").normalize()

internal fun ScriptContext.definitionMissingMessage(module: ModuleDir, dir: Path): Msg =
    Messages.Workdir.definitionDirMissing(fileUri(dir), module.dir)

/** Stops when the definition directory is not there (lint). */
internal fun ScriptContext.requireDefinitionDir(module: ModuleDir): Path {
    val dir = definitionDir(module)
    if (dir.isDirectory()) return dir
    die(definitionMissingMessage(module, dir))
}

/** The kit's `[ -e path ]` for a path relative to [base]. */
internal fun Path.has(relative: String): Boolean = resolve(relative).exists()

private fun ScriptContext.foundWorkdir(): WorkdirLookup.Found? = when (val lookup = lookupWorkdir()) {
    is WorkdirLookup.Found -> lookup
    WorkdirLookup.NotFound -> null
    is WorkdirLookup.Ambiguous -> die(ambiguousWorkdirMessage(lookup))
    is WorkdirLookup.Misconfigured -> die(misconfiguredWorkdirMessage(lookup))
}

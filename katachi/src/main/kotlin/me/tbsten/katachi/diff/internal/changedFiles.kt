package me.tbsten.katachi.diff.internal

import java.io.File
import me.tbsten.katachi.diff.KatachiDiffGitException
import me.tbsten.katachi.dsl.files.FsPath

internal fun changedFiles(root: FsPath, range: DiffRange): List<FileChange> {
    // --relative keeps paths project relative and drops changes outside the project, the part the
    // definition can say nothing about.
    val numstat = git(root, "diff", "--numstat", "-z", "-M", "--relative", range.pinnedRefs)
    val statuses = nameStatus(git(root, "diff", "--name-status", "-z", "-M", "--relative", range.pinnedRefs))
    val changes = parseNumstat(numstat, statuses)
    if (range.after.isNotEmpty()) return changes
    val untracked = git(root, "ls-files", "--others", "--exclude-standard", "-z")
        .split('\u0000').filter { it.isNotEmpty() }
        .map { path ->
            val file = File(root.value, path)
            val binary = runCatching { isBinary(file) }.getOrDefault(false)
            val lines = if (binary) 0 else runCatching { file.useLines { it.count() } }.getOrDefault(0)
            FileChange(path, null, added = lines, deleted = 0, binary = binary, status = ChangeStatus.Untracked)
        }
    return changes + untracked
}

// git's own test (a NUL in the first 8000 bytes), so an untracked file reads "binary" the way a committed one does.
private fun isBinary(file: File): Boolean = file.inputStream().use { input ->
    val head = ByteArray(BINARY_SNIFF_BYTES)
    var read = 0
    while (read < head.size) {
        val count = input.read(head, read, head.size - read)
        if (count < 0) break
        read += count
    }
    (0 until read).any { head[it] == 0.toByte() }
}

// `-z` numstat: "<added>\t<deleted>\t<path>\0", or for a rename "<added>\t<deleted>\t\0<old>\0<new>\0".
internal fun parseNumstat(output: String, statuses: Map<String, ChangeStatus>): List<FileChange> {
    val tokens = output.split('\u0000')
    val changes = mutableListOf<FileChange>()
    var index = 0
    while (index < tokens.size) {
        val head = tokens[index++]
        if (head.isEmpty()) continue
        val parts = head.split('\t', limit = 3)
        if (parts.size < 3) continue
        val binary = parts[0] == "-"
        val added = parts[0].toIntOrNull() ?: 0
        val deleted = parts[1].toIntOrNull() ?: 0
        val (previous, path) = if (parts[2].isEmpty()) {
            val old = tokens.getOrElse(index++) { "" }
            val new = tokens.getOrElse(index++) { "" }
            old to new
        } else {
            null to parts[2]
        }
        val status = if (previous != null) ChangeStatus.Renamed else statuses[path] ?: ChangeStatus.Modified
        changes += FileChange(path, previous, added, deleted, binary, status)
    }
    return changes
}

internal fun nameStatus(output: String): Map<String, ChangeStatus> {
    val tokens = output.split('\u0000')
    val statuses = mutableMapOf<String, ChangeStatus>()
    var index = 0
    while (index < tokens.size) {
        val code = tokens[index++]
        if (code.isEmpty()) continue
        when (code.first()) {
            'R', 'C' -> {
                index++
                statuses[tokens.getOrElse(index++) { "" }] = ChangeStatus.Renamed
            }
            'A' -> statuses[tokens.getOrElse(index++) { "" }] = ChangeStatus.Added
            'D' -> statuses[tokens.getOrElse(index++) { "" }] = ChangeStatus.Deleted
            else -> statuses[tokens.getOrElse(index++) { "" }] = ChangeStatus.Modified
        }
    }
    return statuses
}

internal fun revParse(root: FsPath, ref: String): String = git(root, "rev-parse", "--verify", "$ref^{commit}").trim()

internal fun git(root: FsPath, vararg args: String): String {
    val result = run(root, listOf("git", *args))
    if (result.exitCode != 0) throw KatachiDiffGitException(command = "git ${args.joinToString(" ")}", stderr = result.stderr)
    return result.stdout
}

package me.tbsten.katachi.check.internal

import me.tbsten.katachi.check.MissingFile
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.dsl.files.internal.GitTrackedFileSystem
import me.tbsten.katachi.internal.catching

// A declared file that is on the disk but that the file selection does not show: it is "missing" only to the
// check. `files = gitTracked()` (the default) is the one that does this, for a file git ignores.
internal fun leftOutBy(unfiltered: KatachiFileSystem, shown: KatachiFileSystem, path: FsPath): MissingFile.LeftOutBy? {
    val onDisk = catching { unfiltered.exists(path) && !unfiltered.isDirectory(path) }.getOrDefault(false)
    if (!onDisk) return null
    return if (shown is GitTrackedFileSystem) MissingFile.LeftOutBy.GitIgnore else MissingFile.LeftOutBy.FileSelection
}

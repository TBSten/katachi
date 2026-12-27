package me.tbsten.katachi.dsl.files.internal

import me.tbsten.katachi.dsl.files.FsPath

// Asked of the unfiltered tree, and only at a path a layout declares with `symlink()`. A file system that does not
// implement this cannot tell a link from a file, so `symlink()` reads like `file()` there.
internal interface SymbolicLinks {
    // The text the link holds, relative or absolute, whether or not anything is there. null when path is no link.
    fun linkTextAt(path: FsPath): String?
}

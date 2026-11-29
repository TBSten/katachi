package me.tbsten.katachi.test.processor

import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.KatachiFileSystem

/** A tree that answers normally and remembers how often it was listed. */
internal class CountingFileSystem(private val delegate: KatachiFileSystem) : KatachiFileSystem {
    var listCalls: Int = 0
        private set

    override val workingDirectory: FsPath get() = delegate.workingDirectory

    override fun exists(path: FsPath): Boolean = delegate.exists(path)

    override fun isDirectory(path: FsPath): Boolean = delegate.isDirectory(path)

    override fun list(directory: FsPath): List<FsPath> {
        listCalls++
        return delegate.list(directory)
    }

    override fun toString(): String = "CountingFileSystem($delegate)"
}

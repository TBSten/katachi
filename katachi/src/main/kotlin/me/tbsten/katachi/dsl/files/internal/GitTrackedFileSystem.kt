package me.tbsten.katachi.dsl.files.internal

import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.internal.fileUri

// `dotGit` is the `.git` at or above the root that made an answer from git required. It is there when git gave no
// answer at all, and null once git has accepted the root.
internal sealed interface GitProblem {
    fun explain(command: String, root: FsPath): String

    class CannotStart(
        val dotGit: FsPath? = null,
    ) : GitProblem {
        override fun explain(command: String, root: FsPath): String {
            if (dotGit == null) {
                return "Cannot run `$command` in ${fileUri(root.value)}. katachi checks the files git " +
                    "reports for this project; set `files = wholeTree()` in `architecture { }` to walk the " +
                    "whole directory tree instead."
            }
            return buildString {
                appendLine(
                    "Cannot run `$command` in ${fileUri(root.value)} , although ${fileUri(dotGit.value)} exists.",
                )
                appendLine(GIT_REQUIRED)
                append("Install git, or put it on the PATH the check runs with; or $WHOLE_TREE_INSTEAD")
            }
        }
    }

    class TimedOut(
        val seconds: Long,
    ) : GitProblem {
        override fun explain(command: String, root: FsPath): String =
            "`$command` in ${fileUri(root.value)} did not finish within $seconds seconds."
    }

    // The JDK lists a name its file-name encoding cannot hold as `?????`, so the name git printed would never match
    // a file on the disk and the file would drop out of every check without a word.
    class UnreadableNames(
        val encoding: String,
        val names: List<String>,
    ) : GitProblem {
        override fun explain(command: String, root: FsPath): String = buildString {
            appendLine(
                "The JVM's file-name encoding is $encoding, which cannot hold ${names.size} file name(s) that " +
                    "`$command` reported in ${fileUri(root.value)}:",
            )
            for (name in names.take(UNREADABLE_NAMES_SHOWN)) appendLine("  $name")
            if (names.size > UNREADABLE_NAMES_SHOWN) appendLine("  ... and ${names.size - UNREADABLE_NAMES_SHOWN} more")
            appendLine("katachi cannot find these files on the disk, so they would be left out of the check without a word.")
            append("Run with a UTF-8 locale, for example `LC_ALL=C.UTF-8` (a Docker or CI image often has none).")
        }
    }

    // git accepted the root but lists no file below it although the directory holds some: every file is ignored, most
    // often by the .gitignore of a repository the project sits in (a checkout under an ignored `.local/` or `tmp/`).
    class ListsNothing(
        val entries: Int,
    ) : GitProblem {
        override fun explain(command: String, root: FsPath): String = buildString {
            appendLine(
                "`$command` in ${fileUri(root.value)} lists no file, although the directory holds $entries " +
                    "entr${if (entries == 1) "y" else "ies"} besides `.git`.",
            )
            appendLine(
                "Every file there is ignored by git, for example by the .gitignore of a repository that " +
                    "contains this project (`git check-ignore -v .` names the rule). Checking nothing would " +
                    "report no violation at all, so the check stops.",
            )
            append("Remove the ignore rule, run the project outside that repository, or $WHOLE_TREE_INSTEAD")
        }
    }

    class Failed(
        val exitCode: Int,
        val stderr: String,
        val dotGit: FsPath? = null,
    ) : GitProblem {
        override fun explain(command: String, root: FsPath): String {
            if (dotGit == null) return "`$command` in ${fileUri(root.value)} exited with $exitCode: $stderr"
            return buildString {
                appendLine(
                    "`$command` in ${fileUri(root.value)} exited with $exitCode, although ${fileUri(dotGit.value)} exists.",
                )
                if (stderr.isNotEmpty()) {
                    appendLine("git said:")
                    for (line in stderr.lines()) appendLine("  $line".trimEnd())
                }
                appendLine(GIT_REQUIRED)
                val fix = if (stderr.isEmpty()) "Run `$command` there to see why" else "Fix what git reports"
                append("$fix, or $WHOLE_TREE_INSTEAD")
            }
        }
    }
}

private const val UNREADABLE_NAMES_SHOWN: Int = 5

private const val GIT_REQUIRED: String =
    "With a .git at the project root or above it, katachi takes the project's files from git, and does not " +
        "fall back to every file on disk: that would check build output and ignored files too, and give other " +
        "results than a run where git works."

private const val WHOLE_TREE_INSTEAD: String =
    "set `files = wholeTree()` in `architecture { }` to check every file on disk instead."

internal class GitTrackedFileSystem(
    private val delegate: KatachiFileSystem,
    private val root: FsPath,
    trackedPaths: Collection<String>,
) : KatachiFileSystem, OutsideProjectDirectories {
    // Kept in NFC and looked up in NFC: unless core.precomposeunicode is true, git on macOS prints a name as the
    // disk spells it (NFD when Finder or a Mac zip wrote it), while the JDK lists it in NFC.
    private val visibleFiles: Set<FsPath>
    private val visibleDirectories: Set<FsPath>

    init {
        val nfcRoot = root.toNfc()
        val files = mutableSetOf<FsPath>()
        val directories = mutableSetOf(nfcRoot)
        for (relative in trackedPaths) {
            val path = (root / relative).toNfc()
            if (path == nfcRoot) continue
            files += path
            // Every directory in the set already has all of its ancestors up to [root] in it
            // ([root] is there from the start), so the walk up stops at the first one seen.
            var parent = path.parent
            while (parent != null && parent.startsWith(nfcRoot)) {
                if (!directories.add(parent)) break
                parent = parent.parent
            }
        }
        visibleFiles = files
        visibleDirectories = directories
    }

    override val workingDirectory: FsPath get() = delegate.workingDirectory

    override fun exists(path: FsPath): Boolean =
        (!isFiltered(path) || isVisible(path)) && delegate.exists(path)

    override fun isDirectory(path: FsPath): Boolean =
        (!isFiltered(path) || path.toNfc() in visibleDirectories) && delegate.isDirectory(path)

    override fun list(directory: FsPath): List<FsPath> =
        delegate.list(directory).filter { !isFiltered(it) || isVisible(it) }

    // A path git printed as one entry — a submodule, a nested repository — sits in
    // [visibleFiles] rather than [visibleDirectories], and is not outside the project.
    override fun holdsNothingOfTheProject(directory: FsPath): Boolean =
        isFiltered(directory) && !isVisible(directory)

    override fun toString(): String =
        "GitTrackedFileSystem($root, files=${visibleFiles.size})"

    private fun isFiltered(path: FsPath): Boolean = path != root && path.startsWith(root)

    private fun isVisible(path: FsPath): Boolean {
        val key = path.toNfc()
        return key in visibleFiles || key in visibleDirectories
    }

    // An NFC path (any ASCII one) is returned as is, so the usual lookup builds no new string.
    private fun FsPath.toNfc(): FsPath =
        if (java.text.Normalizer.isNormalized(value, java.text.Normalizer.Form.NFC)) {
            this
        } else {
            FsPath.of(java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFC))
        }
}

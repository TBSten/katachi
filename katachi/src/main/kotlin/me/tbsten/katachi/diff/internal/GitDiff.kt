package me.tbsten.katachi.diff.internal

import java.security.MessageDigest
import me.tbsten.katachi.diff.KatachiDiffPullRequestException
import me.tbsten.katachi.dsl.files.FsPath

internal class FileChange(
    /** Project relative, `/` separated. The new path for a rename. */
    val path: String,
    /** The old path of a rename, project relative; null otherwise. */
    val previousPath: String?,
    val added: Int,
    val deleted: Int,
    val binary: Boolean,
    val status: ChangeStatus,
) {
    val total: Int get() = added + deleted
}

internal enum class ChangeStatus(val label: String) {
    Added("added"),
    Modified("modified"),
    Deleted("deleted"),
    Renamed("renamed"),
    Untracked("untracked"),
}

/** Which two trees are compared, and how the reader can look at one file of it again. */
internal class DiffRange(
    val before: String,
    /** Empty for the working tree. */
    val after: String,
    /** `...` for a pull request: GitHub compares against the merge base. */
    val separator: String,
    val beforeSha: String,
    val afterSha: String?,
    val pullRequest: PullRequest?,
    val github: GitHubRepository?,
    /** Where the project root sits inside the repository, `/` terminated or empty. */
    val repositoryPrefix: String,
) {
    val label: String
        get() = pullRequest?.let { "PR #${it.number}" }
            ?: if (after.isEmpty()) {
                "${pinned(before, beforeSha)}..(working tree)"
            } else {
                "${pinned(before, beforeSha)}$separator${pinned(after, afterSha)}"
            }

    /**
     * The range as commit SHAs, resolved once when the report was made. The report and the commands
     * copied from it keep pointing at the same commits after `HEAD` or a branch moves on.
     */
    val pinnedRefs: String
        get() = afterSha?.let { "$beforeSha$separator$it" } ?: beforeSha

    /**
     * A command that shows [change] again, run from the repository root (the paths GitHub shows).
     * `git diff` never shows an untracked file, so that one is compared with an empty file instead.
     * Every path is shell quoted: the reader pastes this into a shell, and the author of the change picks the names.
     */
    fun gitDiffCommand(change: FileChange): String {
        val path = shellQuote(repositoryPrefix + change.path)
        val previous = change.previousPath
        return when {
            change.status == ChangeStatus.Untracked -> "git diff --no-index -- /dev/null $path"
            // git only pairs a rename up when both paths are in the pathspec; the new path alone shows a whole new file.
            previous != null -> "git diff -M $pinnedRefs -- ${shellQuote(repositoryPrefix + previous)} $path"
            else -> "git diff $pinnedRefs -- $path"
        }
    }

    /** A link to [path]'s diff on GitHub, or null when the diff has no counterpart there (the working tree). */
    fun githubUrl(path: String): String? {
        val repository = github ?: return null
        val anchor = "diff-" + sha256(repositoryPrefix + path)
        pullRequest?.let { return "${it.url}/files#$anchor" }
        val head = afterSha ?: return null
        return "${repository.webUrl}/compare/$beforeSha$separator$head#$anchor"
    }
}

// The ref the reader typed stays readable; the short SHA says which commit it meant when the report was made.
private fun pinned(ref: String, sha: String?): String =
    if (sha == null || sha.startsWith(ref)) ref else "$ref (${sha.take(7)})"

// A plain path stays as it is so that the usual command reads as typed; anything else goes in POSIX single quotes.
internal fun shellQuote(word: String): String =
    if (word.isNotEmpty() && word.all { it in SHELL_SAFE }) word else "'" + word.replace("'", "'\\''") + "'"

private val SHELL_SAFE: Set<Char> = (('a'..'z') + ('A'..'Z') + ('0'..'9') + "@%+=:,./_-".toList()).toSet()

internal class PullRequest(val number: Int, val url: String)

internal class GitHubRepository(val owner: String, val name: String) {
    val webUrl: String get() = "https://github.com/$owner/$name"
}

internal fun resolveDiffRange(root: FsPath, before: String, after: String, pr: String): DiffRange {
    val github = githubRepositoryOf(root)
    val prefix = git(root, "rev-parse", "--show-prefix").trim()
    if (pr.isNotEmpty()) {
        val view = gh(
            root,
            pr,
            "view",
            pr,
            "--json",
            "number,url,baseRefOid,headRefOid",
            "--jq",
            ".number,.url,.baseRefOid,.headRefOid",
        )
        val (number, url, base, head) = view.lines().map { it.trim() }.filter { it.isNotEmpty() }
            .takeIf { it.size == 4 } ?: throw KatachiDiffPullRequestException(pr, "Unexpected output: $view")
        return DiffRange(
            before = base,
            after = head,
            separator = "...",
            beforeSha = base,
            afterSha = head,
            pullRequest = PullRequest(number.toIntOrNull() ?: 0, url),
            github = github,
            repositoryPrefix = prefix,
        )
    }
    return DiffRange(
        before = before,
        after = after,
        separator = "..",
        beforeSha = revParse(root, before),
        afterSha = after.takeIf { it.isNotEmpty() }?.let { revParse(root, it) },
        pullRequest = null,
        github = github,
        repositoryPrefix = prefix,
    )
}

private fun githubRepositoryOf(root: FsPath): GitHubRepository? {
    val url = runCatching { git(root, "remote", "get-url", "origin").trim() }.getOrNull() ?: return null
    val match = GITHUB_REMOTE.find(url) ?: return null
    return GitHubRepository(owner = match.groupValues[1], name = match.groupValues[2].removeSuffix(".git"))
}

private fun gh(root: FsPath, pr: String, vararg args: String): String {
    val result = run(root, listOf("gh", "pr", *args))
    if (result.exitCode != 0) throw KatachiDiffPullRequestException(pr = pr, stderr = result.stderr)
    return result.stdout
}

// GitHub anchors each file of a diff page at `diff-<sha256 of its repository relative path>`.
private fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

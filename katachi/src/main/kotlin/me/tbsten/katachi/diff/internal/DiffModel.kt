package me.tbsten.katachi.diff.internal

import kotlin.math.ceil
import me.tbsten.katachi.dsl.Group
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.dsl.Title

internal class DiffReportModel(
    val range: DiffRange,
    val nodes: List<DiffNode>,
    /**
     * Changed files no role allows, outside every ignored directory, still there after the change and not held
     * back by the baseline: the architecture test fails on them.
     */
    val unassigned: List<FileChange>,
    val changes: List<FileChange>,
    /** The changed files the per-file listings show; the summary always counts every file. */
    val shown: Set<FileChange> = changes.toSet(),
    /** The limit [shown] was cut to, or 0 for none. */
    val maxFiles: Int = 0,
    /** The weighted diff lines at which a row's importance is full; every row is measured against it. */
    val fullImportanceLines: Int = DEFAULT_FULL_IMPORTANCE_LINES,
    /** Changed files under a directory the layout `ignore()`s: no role owns them, and the architecture test does not look at them. */
    val ignored: List<FileChange> = emptyList(),
    /** Files no role allows that the change deletes: gone after it, so the architecture test does not look at them any more. */
    val removed: List<FileChange> = emptyList(),
    /** Changed files no role allows whose layout violation the baseline holds back: the architecture test does not fail on them. */
    val baselined: List<FileChange> = emptyList(),
) {
    /** How many changed files the per-file listings leave out. */
    val hiddenCount: Int get() = changes.size - shown.size
    val added: Int get() = changes.sumOf { it.added }
    val deleted: Int get() = changes.sumOf { it.deleted }
}

internal sealed class DiffNode {
    abstract val name: String
    abstract val qualifiedName: String
    abstract val title: String?
    abstract val added: Int
    abstract val deleted: Int

    /** Changed lines multiplied by the weight that applies; the heat is read from this. */
    abstract val score: Double
    abstract val fileCount: Int
    val total: Int get() = added + deleted
    val changed: Boolean get() = fileCount > 0

    class GroupNode(val group: Group, val children: List<DiffNode>) : DiffNode() {
        override val name: String get() = group.name
        override val qualifiedName: String get() = group.qualifiedName
        override val title: String? get() = group[Title]
        override val added: Int = children.sumOf { it.added }
        override val deleted: Int = children.sumOf { it.deleted }
        override val score: Double = children.sumOf { it.score }
        override val fileCount: Int = children.sumOf { it.fileCount }
    }

    class RoleNode(val role: Role, val weight: Double, val files: List<FileDiff>) : DiffNode() {
        override val name: String get() = role.name
        override val qualifiedName: String get() = role.qualifiedName
        override val title: String? get() = role[Title]
        override val added: Int = files.sumOf { it.change.added }
        override val deleted: Int = files.sumOf { it.change.deleted }
        override val score: Double = files.sumOf { it.change.total } * weight
        override val fileCount: Int get() = files.size
    }

    fun roles(): List<RoleNode> = when (this) {
        is RoleNode -> listOf(this)
        is GroupNode -> children.flatMap { it.roles() }
    }
}

internal class FileDiff(val change: FileChange, val shortPath: String)

/** 0 for no change, then 1 to [HEAT_LEVELS] out of [full]; a score past [full] stays at the top level. */
internal fun heatLevel(score: Double, full: Int): Int =
    if (score <= 0.0 || full <= 0) 0 else ceil(minOf(score, full.toDouble()) / full * HEAT_LEVELS).toInt().coerceIn(1, HEAT_LEVELS)

internal const val HEAT_LEVELS: Int = 5

internal const val DEFAULT_FULL_IMPORTANCE_LINES: Int = 400

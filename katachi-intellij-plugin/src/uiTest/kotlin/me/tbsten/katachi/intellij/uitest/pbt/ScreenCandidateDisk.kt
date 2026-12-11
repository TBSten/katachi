package me.tbsten.katachi.intellij.uitest.pbt

import kotlinx.coroutines.CompletableDeferred
import me.tbsten.katachi.intellij.data.placement.DirectoryLister
import me.tbsten.katachi.intellij.presentation.KatachiScreenState
import java.nio.file.Path

/**
 * The disk a [ScreenMachine]'s capture fields read their candidates from ([Op.DiskChanged]), and the reads of it that are
 * held from [Op.HoldCandidateReads] until [Op.Release].
 */
internal class ScreenCandidateDisk(private val reached: MutableMap<String, Int>) {
    val disk = FakeDisk()

    /** While set, a candidate read waits on a gate of [readGates] before it reads ([Op.HoldCandidateReads] .. [Op.Release]). */
    var holdingReads = false
        private set
    private val readGates = mutableListOf<CompletableDeferred<Unit>>()

    /**
     * What the read that runs now sees: a held read answers for the disk as it was when it was asked, not as it is when it
     * is let go (a real read takes time, and the disk moves meanwhile). `null`: the disk as it is.
     */
    private var readsSeen: Set<Path>? = null

    /** The lister the harness reads candidates with. */
    val lister = DirectoryLister { directory ->
        (readsSeen ?: disk.dirs).filter { it.parent == directory }.map { it.fileName.toString() }
    }

    /** What the harness runs before each candidate read. */
    suspend fun settle() {
        if (holdingReads) {
            val askedWhen = disk.dirs.toSet()
            val gate = CompletableDeferred<Unit>()
            readGates += gate
            reached.merge("candidate read held", 1, Int::plus)
            gate.await()
            // The read follows at once on the same dispatcher, before any other task can change this.
            readsSeen = askedWhen
        } else {
            readsSeen = null
        }
    }

    fun holdReads() {
        holdingReads = true
    }

    /** Lets every held read go, the newest first. */
    fun releaseReads() {
        holdingReads = false
        if (readGates.size >= 2) reached.merge("several held candidate reads released", 1, Int::plus)
        // The newest question is answered first: whatever answers an older one afterwards is stale.
        readGates.asReversed().forEach { it.complete(Unit) }
        readGates.clear()
    }

    /**
     * A directory appears or goes under the directory above one of the capture fields of the list (their levels above made
     * from the values typed so far), or nothing when no field has one yet.
     */
    fun change(op: Op.DiskChanged, state: KatachiScreenState) {
        val parents = candidateParentsOf(state)
        val (parent, root) = parents.getOrNull(op.pick % parents.size.coerceAtLeast(1)) ?: return
        if (op.add) {
            disk.add(parent.resolve(DISK_NAMES[op.name % DISK_NAMES.size]), root)
            reached.merge("disk: directory added", 1, Int::plus)
        } else {
            val children = disk.childrenOf(parent).sorted()
            if (children.isEmpty()) return
            disk.remove(parent.resolve(children[op.name % children.size]))
            reached.merge("disk: directory removed", 1, Int::plus)
        }
    }

    fun close() {
        readGates.forEach { it.complete(Unit) }
    }
}

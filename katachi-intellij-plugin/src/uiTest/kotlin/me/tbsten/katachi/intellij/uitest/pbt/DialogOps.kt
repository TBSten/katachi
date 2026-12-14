package me.tbsten.katachi.intellij.uitest.pbt

import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.choose
import io.kotest.property.arbitrary.constant
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.file
import me.tbsten.katachi.intellij.testing.template

// Where the generate dialog is opened from, and what is done in it: the operations and the scenarios of its property tests.

/** Where the dialog is opened from. The numbers pick among what the world holds, so that a shrunk value stays valid. */
internal data class OriginPick(
    /** A notification on a file (`true`) or the New menu on a directory. */
    val editor: Boolean,
    val template: Int,
    val values: Int,
    val depth: Int,
    val leaf: Int,
    val form: Int,
)

internal val originPickArb: Arb<OriginPick> = arbitrary {
    OriginPick(
        editor = Arb.int(0..1).bind() == 0,
        template = Arb.int(0..50).bind(),
        values = Arb.int(0..1000).bind(),
        depth = Arb.int(0..50).bind(),
        leaf = Arb.int(0..50).bind(),
        form = Arb.int(0..5).bind(),
    )
}

/** What is on disk at the target, as far as the existing-file notice tells. */
internal enum class DiskKind { Missing, EmptyFile, Provisional, Content }

internal sealed interface DialogOp {
    /** The template select box: the n-th candidate. */
    data class SelectTemplate(val pick: Int) : DialogOp

    /** The definition select box (only there with two or more definitions). */
    data class SelectDefinition(val pick: Int) : DialogOp

    data class Type(val field: Int, val text: String) : DialogOp

    data class Clear(val field: Int) : DialogOp

    /** A candidate of a capture field's popup is taken ([pick] chooses the field among those offering candidates): its text becomes the candidate. */
    data class PickCandidate(val pick: Int, val index: Int) : DialogOp

    /** A directory appears or goes under the directory above a capture field, and the files-changed event follows (see `Op.DiskChanged`). */
    data class DiskChanged(val add: Boolean, val pick: Int, val name: Int) : DialogOp

    /** The shared list changes: some templates go. */
    data class Shrink(val salt: Int) : DialogOp

    /** The shared list changes: every template is back, in the JSON's order. */
    data object Restore : DialogOp

    /** The shared list changes: each definition's order rotates. */
    data class Rotate(val by: Int) : DialogOp

    /** Something outside writes the target file (a VFS event follows). */
    data class ExternalWrite(val kind: DiskKind) : DialogOp

    /** The dialog is cancelled: [mode] 0 = at rest, 1 = right after an input, 2 = between the input and its check. */
    data class Cancel(val mode: Int) : DialogOp

    /** [Generate]: the ViewModel's request, when it can be pressed. */
    data object Generate : DialogOp
}

private val texts = listOf(
    "", " ", "Home", "profile", "日本語", "a/b", "a.b", "..", "abc", "007", "-0", "+7", "A", "B", "Z", "true", "false", "x".repeat(40), "Foo Bar",
) + DISK_NAMES + listOf("ho", "brand-new")

internal val dialogOpArb: Arb<DialogOp> = Arb.choose(
    8 to Arb.int(0..30).map<Int, DialogOp> { DialogOp.SelectTemplate(it) },
    4 to Arb.int(0..5).map<Int, DialogOp> { DialogOp.SelectDefinition(it) },
    16 to arbitrary<DialogOp> { DialogOp.Type(Arb.int(0..12).bind(), Arb.element(texts).bind()) },
    3 to Arb.int(0..12).map<Int, DialogOp> { DialogOp.Clear(it) },
    3 to Arb.int(0..1000).map<Int, DialogOp> { DialogOp.Shrink(it) },
    2 to Arb.constant<DialogOp>(DialogOp.Restore),
    1 to Arb.int(1..4).map<Int, DialogOp> { DialogOp.Rotate(it) },
    5 to Arb.enum<DiskKind>().map<DiskKind, DialogOp> { DialogOp.ExternalWrite(it) },
    1 to Arb.int(0..2).map<Int, DialogOp> { DialogOp.Cancel(it) },
    6 to arbitrary<DialogOp> { DialogOp.PickCandidate(Arb.int(0..12).bind(), Arb.int(0..12).bind()) },
    10 to arbitrary<DialogOp> { DialogOp.DiskChanged(Arb.int(0..1).bind() == 0, Arb.int(0..12).bind(), Arb.int(DISK_NAMES.indices).bind()) },
    4 to Arb.constant<DialogOp>(DialogOp.Generate),
)

internal data class DialogScenario(val world: DialogWorld, val origin: OriginPick, val ops: List<DialogOp>) {
    override fun toString(): String = "\n  world=$world\n  origin=$origin\n  ops=$ops"
}

internal fun dialogScenarioArb(worlds: Arb<DialogWorld>, opCount: IntRange): Arb<DialogScenario> = arbitrary {
    DialogScenario(worlds.bind(), originPickArb.bind(), Arb.list(dialogOpArb, opCount).bind())
}

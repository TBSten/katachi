package me.tbsten.katachi.intellij.uitest.dialog

import me.tbsten.katachi.intellij.model.ParameterModel
import me.tbsten.katachi.intellij.model.allParametersOf
import me.tbsten.katachi.intellij.presentation.FieldSlot
import me.tbsten.katachi.intellij.presentation.FieldUi
import me.tbsten.katachi.intellij.presentation.dialog.GenerateDialogListNotice
import me.tbsten.katachi.intellij.presentation.dialog.GenerateDialogState
import me.tbsten.katachi.intellij.presentation.dialog.dialogFieldsUiOf
import me.tbsten.katachi.intellij.ui.dialog.PropertiesGenerateDialogStrings
import me.tbsten.katachi.intellij.uitest.pbt.CandidateReference
import me.tbsten.katachi.intellij.uitest.pbt.DISK_NAMES
import me.tbsten.katachi.intellij.uitest.pbt.DialogOp
import me.tbsten.katachi.intellij.uitest.pbt.FakeDisk

// What a DialogMachine step does to the candidates and the disk under them, and what it counts as reached.

/**
 * What the popup does on a candidate: the field's text becomes it. The popup lists what the typed text is a prefix of.
 * The index of the field among the state's fields and the value, or `null` when no field shows a candidate.
 */
internal fun candidatePickOf(state: GenerateDialogState, op: DialogOp.PickCandidate): Pair<Int, String>? {
    val fields = dialogFieldsUiOf(state, PropertiesGenerateDialogStrings.english()).filterIsInstance<FieldUi.Text>().filter { it.suggestions != null }
    val field = fields.getOrNull(op.pick % fields.size.coerceAtLeast(1)) ?: return null
    val shown = field.suggestions!!.values.filter { it.startsWith(field.value, ignoreCase = true) }
    val value = shown.getOrNull(op.index % shown.size.coerceAtLeast(1)) ?: return null
    return state.fields.indexOfFirst { it.name == field.id.parameterName } to value
}

/**
 * A directory appears or goes under the directory above a capture field of the selected template. The key it reached, or
 * `null` when nothing changed (no field has such a directory yet, or there was nothing to remove).
 */
internal fun FakeDisk.changeUnderCapture(op: DialogOp.DiskChanged, state: GenerateDialogState): String? {
    val selected = state.selected ?: return null
    val detail = selected.template.detail ?: return null
    val root = selected.module.linkedRootPath
    val entered = state.form.inputsOf(selected.id)
    val parents = allParametersOf(detail).filterIsInstance<ParameterModel.CaptureParam>().mapNotNull { capture ->
        val pattern = CandidateReference.patternHolding(detail.files.map { it.pattern }, capture.name) ?: return@mapNotNull null
        CandidateReference.parentOf(pattern, capture.name, entered, root)
    }.distinct().sortedBy { it.toString() }
    val parent = parents.getOrNull(op.pick % parents.size.coerceAtLeast(1)) ?: return null
    if (op.add) {
        add(parent.resolve(DISK_NAMES[op.name % DISK_NAMES.size]), root)
        return "disk: directory added"
    }
    val children = childrenOf(parent).sorted()
    if (children.isEmpty()) return null
    remove(parent.resolve(children[op.name % children.size]))
    return "disk: directory removed"
}

/** Counts what the dialog [v] shows, for the coverage report. */
internal fun MutableMap<String, Int>.countDialogReached(v: DialogView, cancelled: Boolean) {
    fun count(key: String) = merge(key, 1, Int::plus)
    val s = v.state
    if (s.definitions.size >= 2) count("two definitions")
    if (s.candidates.size == 1) count("one candidate")
    if (s.listNotice is GenerateDialogListNotice.NoCandidates) count("no candidates")
    if (s.listNotice is GenerateDialogListNotice.TemplateReplaced) count("template replaced")
    s.targetNotice?.let { count("notice $it") }
    if (s.fields.any { it.seeded }) count("seeded")
    if (s.fields.size >= 5) count("many fields")
    if (s.fields.none { it.slot is FieldSlot.Shown && it.slot.parameter !is ParameterModel.CaptureParam }) count("captures only")
    if (s.fields.any { it.slot is FieldSlot.Collapsed }) count("collapsed")
    if (s.canGenerate) count("can generate")
    if (s.captureCandidates.isNotEmpty()) count("candidates in the state")
    if (dialogFieldsUiOf(s, PropertiesGenerateDialogStrings.english()).any { it is FieldUi.Text && it.suggestions != null }) count("candidates shown")
    if (dialogFieldsUiOf(s, PropertiesGenerateDialogStrings.english()).any { it is FieldUi.Text && it.suggestions?.newDirectoryNote != null }) count("new-directory note shown")
    if (cancelled) count("cancelled")
}

package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.model.GenerationItemResult
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.model.ParameterModel
import me.tbsten.katachi.intellij.model.TemplateSetModel
import me.tbsten.katachi.intellij.model.TemplateUnavailability

/** A row outside the running or finished generation: it stays, but cannot be checked. */
internal fun TemplateRowUi.frozen(): TemplateRowUi =
    copy(lead = RowLeadUi.Check(checked = false, enabled = false), isExpanded = null, body = null, note = null, filled = null)

/** The row as it looks while the list is editable. */
internal fun baseRowOf(hit: SearchHit, state: KatachiScreenState, strings: KatachiStrings): TemplateRowUi {
    val row = hit.row
    val template = row.template
    val detail = template.detail
    val inputs = state.form.inputsOf(row.id)
    val checked = state.form.isSelected(row.id)
    val unavailability = template.unavailability
    val hasUnresolved = detail != null && expectedFilesOf(detail, inputs).any { it.location is ExpectedLocation.Unresolved }
    val formVisible = checked && detail != null && unavailability == null &&
        (!hit.isOutsideSearch || row.id in state.view.revealedRows)
    val expanded = formVisible && row.id in state.form.expanded
    val cause = state.view.causes[row.id]
    return TemplateRowUi(
        id = row.id,
        // The row's name is the template's own title (design draft section 6); nothing further
        // qualifies it in the header, so the subtitle carries none.
        name = template.title,
        title = null,
        tooltip = template.summary.summary,
        lead = RowLeadUi.Check(checked = checked, enabled = unavailability == null),
        marker = when {
            unavailability != null -> RowMarker.Blocked
            hasUnresolved -> RowMarker.Warning
            else -> RowMarker.None
        },
        markerTooltip = when (unavailability) {
            TemplateUnavailability.PreviewFailed -> strings.previewFailed
            is TemplateUnavailability.UnknownParameterKind -> strings.unknownKinds(unavailability.kindNames)
            null -> strings.unresolvedTarget.takeIf { hasUnresolved }
        },
        trailing = "",
        isFaint = unavailability != null || hit.isOutsideSearch,
        note = strings.outsideSearch.takeIf { hit.isOutsideSearch },
        // Outside the search the "outside search, selected" note needs the room more.
        filled = filledNoteOf(row, state, strings).takeIf { checked && !expanded && detail != null && !hit.isOutsideSearch },
        isExpanded = expanded.takeIf { formVisible },
        menu = listOfNotNull(
            detail?.let { ActionUi(strings.copyCommand, KatachiIntent.CopyCommand(row.id)) },
            ActionUi(strings.showCause, KatachiIntent.ShowCause(row.id)).takeIf { unavailability == TemplateUnavailability.PreviewFailed },
            ActionUi(strings.openDefinition, KatachiIntent.OpenDefinition(row.id)).takeIf { canOpenDefinition(row, state.snapshots) },
        ),
        body = when {
            cause is CauseState.Loading -> RowBodyUi.Cause(listOf(strings.causeLoading))
            cause is CauseState.Loaded -> RowBodyUi.Cause(cause.lines)
            expanded -> RowBodyUi.Form(formUiOf(row, detail, state, strings))
            else -> null
        },
        highlight = state.view.highlight?.takeIf { it.templateId == row.id }?.sequence,
        set = setRowOf(template.set, strings),
    )
}

/** The badge and member line of a template set's row; `null` for a template. A set whose members are not known shows the badge only. */
internal fun setRowOf(set: TemplateSetModel?, strings: KatachiStrings): SetRowUi? {
    if (set == null) return null
    if (set.members.isEmpty()) return SetRowUi(strings.setBadge)
    val titles = set.members.joinToString(strings.setMemberSeparator) { it.title }
    return SetRowUi(strings.setBadge, titles, "${strings.setMembers(set.members.size)}: $titles")
}

/** "filled 2/3" of a folded form: shown fields holding a value (Booleans always do). */
internal fun filledNoteOf(row: ModuleTemplate, state: KatachiScreenState, strings: KatachiStrings): String {
    val detail = row.template.detail ?: return ""
    val inputs = state.form.inputsOf(row.id)
    val shown = shownParametersOf(detail, inputs)
    val filled = shown.count { it is ParameterModel.BooleanParam || !inputs[it.name].isNullOrBlank() }
    return strings.filledCount(filled, shown.size)
}

internal fun runningRowOf(
    base: TemplateRowUi,
    row: ModuleTemplate,
    running: GenerationState.Running,
    state: KatachiScreenState,
    strings: KatachiStrings,
): TemplateRowUi {
    val status = running.statuses[row.id] ?: GenerationRowStatus.Waiting
    val (lead, trailing) = when (status) {
        GenerationRowStatus.Waiting -> RowStatus.Waiting to strings.rowWaiting
        is GenerationRowStatus.Running -> RowStatus.Running to strings.rowRunning(status.taskPath)
        GenerationRowStatus.AwaitingConflict -> RowStatus.AwaitingConflict to strings.rowAwaitingConflict
        is GenerationRowStatus.Finished -> resultStatusOf(status.result) to resultTrailingOf(status.result, strings)
    }
    val body = if (status is GenerationRowStatus.Running) {
        RowBodyUi.Running(
            taskLine = strings.runningTask(status.taskPath ?: row.module.taskPath(KatachiModule.TEMPLATE_TASK)),
            argsLine = argsSummaryOf(row, state, strings),
        )
    } else {
        null
    }
    return base.copy(lead = RowLeadUi.Status(lead), trailing = trailing, isExpanded = null, note = null, filled = null, body = body, isFaint = false)
}

/** `name = User, withImpl = false`: the typed values generation sends. */
internal fun argsSummaryOf(row: ModuleTemplate, state: KatachiScreenState, strings: KatachiStrings): String {
    val detail = row.template.detail ?: return strings.noArguments
    val inputs = state.form.inputsOf(row.id)
    val sent = shownParametersOf(detail, inputs).mapNotNull { parameter ->
        inputs[parameter.name]?.takeIf { it.isNotBlank() }?.let { "${parameter.name} = ${argValueOf(parameter, it)}" }
    }
    return if (sent.isEmpty()) strings.noArguments else sent.joinToString(", ")
}

internal fun resultTrailingOf(result: GenerationItemResult, strings: KatachiStrings): String = when (result) {
    is GenerationItemResult.Generated -> strings.rowWritten(result.files.size)
    is GenerationItemResult.Skipped -> strings.fileSkipped
    is GenerationItemResult.Failed -> ""
    is GenerationItemResult.StoppedAtConflict -> ""
    is GenerationItemResult.Interrupted -> ""
    GenerationItemResult.NotRun -> strings.rowNotRun
}

internal fun resultRowOf(
    base: TemplateRowUi,
    row: ModuleTemplate,
    result: GenerationItemResult,
    finished: GenerationState.Finished,
    state: KatachiScreenState,
    strings: KatachiStrings,
): TemplateRowUi = base.copy(
    lead = RowLeadUi.Status(resultStatusOf(result)),
    // The result names the template by its title, as the spec's wireframe does; the body says the rest.
    trailing = "",
    isExpanded = null,
    note = null,
    filled = null,
    isFaint = false,
    menu = emptyList(),
    body = RowBodyUi.Result(rowResultUiOf(row, result, finished, state.view, strings)),
)

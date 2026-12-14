package me.tbsten.katachi.intellij.uitest.pbt

import io.kotest.property.arbitrary.filter
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import me.tbsten.katachi.intellij.presentation.BodyUi
import me.tbsten.katachi.intellij.presentation.FieldUi
import me.tbsten.katachi.intellij.presentation.FocusTarget
import me.tbsten.katachi.intellij.presentation.FooterUi
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.KatachiUiState
import me.tbsten.katachi.intellij.presentation.LinkUi
import me.tbsten.katachi.intellij.presentation.ListItemUi
import me.tbsten.katachi.intellij.presentation.ListUi
import me.tbsten.katachi.intellij.presentation.RowBodyUi
import me.tbsten.katachi.intellij.presentation.RowLeadUi
import me.tbsten.katachi.intellij.presentation.RowMarker
import me.tbsten.katachi.intellij.presentation.TemplateRowUi
import me.tbsten.katachi.intellij.presentation.TitleAction
import me.tbsten.katachi.intellij.presentation.navigate

// What the screen offers to each Op at a moment: the operations that are possible on it, as intentsOf lists them.

private fun <T> List<T>.pick(index: Int): T? = if (isEmpty()) null else this[index % size]

private fun ListUi.rows(): List<TemplateRowUi> = items.mapNotNull { (it as? ListItemUi.Row)?.row }

private fun ListUi.fields(): List<FieldUi> = rows().flatMap { (it.body as? RowBodyUi.Form)?.form?.fields.orEmpty() }

/**
 * The intents [op] sends through the screen showing [ui], as the Composables would: only targets
 * that are on screen and enabled. Empty when the screen offers nothing of the kind.
 */
internal fun intentsOf(op: Op, ui: KatachiUiState): List<KatachiIntent> {
    if (op == Op.TitleButton) {
        return listOf(if (ui.titleAction == TitleAction.Stop) KatachiIntent.CancelLoad else KatachiIntent.Reload)
    }
    val list = (ui.body as? BodyUi.Listing)?.list ?: return messageIntentsOf(op, ui.body)
    val footer = list.footer
    return when (op) {
        is Op.Check -> list.rows().filter { (it.lead as? RowLeadUi.Check)?.enabled == true }.pick(op.pick)
            ?.let { listOf(KatachiIntent.ToggleCheck(it.id)) }
        is Op.Fold -> list.rows().filter { it.isExpanded != null }.pick(op.pick)
            ?.let { listOf(KatachiIntent.SetExpanded(it.id, !it.isExpanded!!)) }
        is Op.Type -> list.fields().filterIsInstance<FieldUi.Text>().pick(op.pick)
            ?.let { listOf(KatachiIntent.Input(it.id, TYPED_VALUES[op.value])) }
        is Op.Toggle -> list.fields().filterIsInstance<FieldUi.Bool>().pick(op.pick)
            ?.let { listOf(KatachiIntent.Input(it.id, (!it.checked).toString())) }
        is Op.Choose -> list.fields().filterIsInstance<FieldUi.Choice>().pick(op.pick)
            ?.let { field -> field.options.pick(op.option)?.let { listOf(KatachiIntent.Input(field.id, it)) } }
        is Op.Relink -> list.fields().mapNotNull { linkOf(it) as? LinkUi.Unlinked }.pick(op.pick)?.let { listOf(it.relink) }
        is Op.Multiline -> list.fields().filterIsInstance<FieldUi.Text>().filter { it.isMultiline != null }.pick(op.pick)
            ?.let { listOf(KatachiIntent.ToggleMultiline(it.id)) }
        is Op.Search -> if (list.search.enabled) listOf(KatachiIntent.Search(QUERIES[op.query])) else null
        is Op.OnExisting -> (footer as? FooterUi.Form)?.onExistingOptions?.pick(op.choice)?.let { listOf(it.intent) }
        Op.Generate -> if (footer is FooterUi.Form && footer.generateEnabled) listOf(KatachiIntent.Generate) else null
        Op.GenerateTwice -> if (footer is FooterUi.Form && footer.generateEnabled) listOf(KatachiIntent.Generate, KatachiIntent.Generate) else null
        is Op.FooterButton -> when (footer) {
            is FooterUi.Generating -> listOf(footer.cancel.intent)
            is FooterUi.Result -> footer.actions.pick(op.pick)?.let { listOf(it.intent) }
            is FooterUi.Form -> null
        }
        Op.RevealReason -> (footer as? FooterUi.Form)?.reasonTarget?.let { listOf(KatachiIntent.RevealField(it)) }
        is Op.Banner -> (
            list.banners.flatMap { banner -> banner.actions.map { it.intent } + listOfNotNull(banner.dismiss) } +
                listOfNotNull(list.refresh?.cancel?.intent) + list.emptySearch?.actions?.map { it.intent }.orEmpty()
            ).pick(op.pick)?.let { listOf(it) }
        // The menu shows on a row with an open form, and on a row that cannot be checked (TemplateRow).
        is Op.Menu -> list.rows().filter { it.body is RowBodyUi.Form || it.marker == RowMarker.Blocked }
            .flatMap { row -> row.menu.map { it.intent } }.pick(op.pick)?.let { listOf(it) }
        is Op.Details -> list.rows().mapNotNull { (it.body as? RowBodyUi.Result)?.result?.details?.toggle }.pick(op.pick)?.let { listOf(it) }
        is Op.ModuleBand -> list.items.filterIsInstance<ListItemUi.ModuleHeader>().pick(op.pick)
            ?.let { listOf(KatachiIntent.ToggleModule(it.moduleId)) }
        is Op.MessageButton -> list.rows().flatMap { row ->
            (row.body as? RowBodyUi.Result)?.result?.let { result -> result.actions.map { it.intent } + result.files.mapNotNull { it.open } }.orEmpty()
        }.pick(op.pick)?.let { listOf(it) }
        is Op.TypeCapture -> list.fields().filterIsInstance<FieldUi.Text>().filter { it.hint != null }.pick(op.pick)
            ?.let { listOf(KatachiIntent.Input(it.id, CAPTURE_TEXTS[op.text % CAPTURE_TEXTS.size])) }
        is Op.PickCandidate -> list.fields().filterIsInstance<FieldUi.Text>().filter { it.suggestions != null }.pick(op.pick)?.let { field ->
            // The popup lists the candidates the typed text is a prefix of (CandidateField), and cannot be opened on none.
            field.suggestions!!.values.filter { it.startsWith(field.value, ignoreCase = true) }.pick(op.index)?.let { listOf(KatachiIntent.Input(field.id, it)) }
        }
        is Op.ToggleModuleByKey -> list.items.filterIsInstance<ListItemUi.ModuleHeader>().pick(op.pick)
            ?.let { header -> navigate(list, FocusTarget.ModuleHeader(header.moduleId), BAND_KEYS[op.key % BAND_KEYS.size]).intent }
            ?.let { listOf(it) }
        Op.FocusSearchRequest -> listOf(KatachiIntent.FocusSearch)
        else -> null
    }.orEmpty()
}

/** The buttons of the full-screen states: empty, error, first load. */
private fun messageIntentsOf(op: Op, body: BodyUi): List<KatachiIntent> {
    if (op !is Op.MessageButton && op !is Op.Details) return emptyList()
    val intents = when (body) {
        is BodyUi.Empty -> body.message.actions.map { it.intent }
        is BodyUi.Error -> if (op is Op.Details) listOfNotNull(body.message.details?.toggle) else body.message.actions.map { it.intent }
        is BodyUi.InitialLoading -> body.actions.map { it.intent }
        is BodyUi.Initializing, is BodyUi.Listing -> emptyList()
    }
    val index = (op as? Op.MessageButton)?.pick ?: 0
    return listOfNotNull(intents.pick(index))
}

private fun linkOf(field: FieldUi): LinkUi = when (field) {
    is FieldUi.Text -> field.link
    is FieldUi.Bool -> field.link
    is FieldUi.Choice -> field.link
    is FieldUi.Collapsed -> LinkUi.None
}

package me.tbsten.katachi.intellij.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import me.tbsten.katachi.intellij.presentation.FocusTarget
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.ListUi
import me.tbsten.katachi.intellij.presentation.RowBodyUi
import me.tbsten.katachi.intellij.presentation.RowLeadUi
import me.tbsten.katachi.intellij.presentation.RowMarker
import me.tbsten.katachi.intellij.presentation.SetRowUi
import me.tbsten.katachi.intellij.presentation.TemplateRowUi
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Checkbox
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.icons.AllIconsKeys

@Composable
internal fun RowHeader(row: TemplateRowUi, list: ListUi, focus: ListFocusController, onIntent: (KatachiIntent) -> Unit, modifier: Modifier) {
    val lead = row.lead
    val canToggle = lead is RowLeadUi.Check && lead.enabled
    BoxWithConstraints(modifier.fillMaxWidth().highlighted(row.highlight != null)) {
        // The name keeps priority over the title and the trailing text, but never all of the line.
        val nameMax = maxWidth * 0.55f
        val trailingMax = maxWidth * 0.6f
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = RowHeight)
                .clickable(enabled = canToggle) { onIntent(KatachiIntent.ToggleCheck(row.id)) }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoldToggle(row, onIntent)
            Box(Modifier.widthIn(min = LeadSize), contentAlignment = Alignment.Center) {
                when (lead) {
                    is RowLeadUi.Check -> Checkbox(
                        checked = lead.checked,
                        onCheckedChange = { onIntent(KatachiIntent.ToggleCheck(row.id)) },
                        enabled = lead.enabled,
                        modifier = Modifier.listFocus(FocusTarget.Row(row.id), focus, list, onIntent).testTag(KatachiTestTags.check(row.id)),
                    )
                    is RowLeadUi.Status -> StatusIcon(lead.status)
                }
            }
            Spacer(Modifier.width(6.dp))
            if (row.marker != RowMarker.None) {
                val icon = if (row.marker == RowMarker.Blocked) AllIconsKeys.General.Error else AllIconsKeys.General.Warning
                WithTooltip(row.markerTooltip) { Icon(icon, contentDescription = row.markerTooltip, modifier = Modifier.padding(end = 4.dp).size(14.dp)) }
            }
            WithTooltip(row.tooltip, Modifier.widthIn(max = nameMax)) {
                Text(
                    row.name,
                    color = if (row.isFaint) faintText else JewelTheme.globalColors.text.normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            row.set?.let { SetBadge(row, it) }
            RowSubtitle(row, Modifier.weight(1f).padding(start = 8.dp))
            listOfNotNull(row.filled, row.trailing.takeIf { it.isNotEmpty() }).forEach { text ->
                Text(
                    text,
                    color = faintText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp).widthIn(max = trailingMax),
                )
            }
            // The menu shows on a row whose form is open, and on a row that cannot be checked
            // ("show cause"); a plain row stays quiet.
            if (row.menu.isNotEmpty() && (row.body is RowBodyUi.Form || row.marker == RowMarker.Blocked)) {
                Spacer(Modifier.width(4.dp))
                MoreMenu(row.menu, onIntent, Modifier.testTag(KatachiTestTags.moreMenu(row.id)))
            }
        }
    }
}

/** The highlighted header: a tint of the focus colour and a bar on its left edge (C2). */
@Composable
private fun Modifier.highlighted(on: Boolean): Modifier {
    if (!on) return this
    val accent = JewelTheme.globalColors.outlines.focused
    return testTag(KatachiTestTags.HIGHLIGHTED)
        .background(accent.copy(alpha = 0.18f))
        .drawBehind { drawRect(accent, size = Size(3.dp.toPx(), size.height)) }
}

/** The height of a row's header, whether it shows a checkbox or a status icon. */
private val RowHeight = 26.dp

/** The checkbox's footprint; status icons sit centred in the same box so names line up. */
private val LeadSize = 24.dp

/** ▾ / ▸ of a checked row: folds the form but keeps the row checked (spec 04). */
@Composable
private fun FoldToggle(row: TemplateRowUi, onIntent: (KatachiIntent) -> Unit) {
    val expanded = row.isExpanded
    Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
        if (expanded != null) {
            Icon(
                if (expanded) AllIconsKeys.General.ChevronDown else AllIconsKeys.General.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(14.dp).clickable { onIntent(KatachiIntent.SetExpanded(row.id, !expanded)) },
            )
        }
    }
    Spacer(Modifier.width(2.dp))
}

/** The "set" badge after a template set's name. */
@Composable
private fun SetBadge(row: TemplateRowUi, set: SetRowUi) {
    Text(
        set.badge,
        color = faintText,
        maxLines = 1,
        modifier = Modifier.padding(start = 6.dp).testTag(KatachiTestTags.setBadge(row.id)),
    )
}

/** "outside search, selected" and the title, faint, after the name; ellipsized first. */
@Composable
private fun RowSubtitle(row: TemplateRowUi, modifier: Modifier) {
    val faint = faintText
    val text = buildAnnotatedString {
        row.note?.let { withStyle(SpanStyle(color = faint)) { append(it) } }
        row.title?.let {
            if (length > 0) append("  ")
            withStyle(SpanStyle(color = faint)) { append(it) }
        }
    }
    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

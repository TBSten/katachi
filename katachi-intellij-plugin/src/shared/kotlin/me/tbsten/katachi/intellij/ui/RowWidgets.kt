package me.tbsten.katachi.intellij.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import me.tbsten.katachi.intellij.presentation.ActionUi
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.IconButton
import org.jetbrains.jewel.ui.component.PopupMenu
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.Tooltip
import org.jetbrains.jewel.ui.icons.AllIconsKeys

/** Where the inline form's vertical line sits: under the checkbox, one indent step (spec 03). */
internal val FormIndent = 38.dp

// The IDE's Jewel marks Tooltip with Compose's ExperimentalFoundationApi; the standalone one does not.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WithTooltip(tooltip: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (tooltip == null) {
        Box(modifier) { content() }
    } else {
        Tooltip(tooltip = { Text(tooltip) }, modifier = modifier, content = content)
    }
}

/** The `⋯` of a row: copy the command, show the cause. */
@Composable
internal fun MoreMenu(actions: List<ActionUi>, onIntent: (KatachiIntent) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = modifier.size(20.dp)) {
            Icon(AllIconsKeys.Actions.MoreHorizontal, contentDescription = null, modifier = Modifier.size(16.dp))
        }
        if (open) {
            PopupMenu(onDismissRequest = { open = false; true }, horizontalAlignment = Alignment.End) {
                actions.forEach { action ->
                    selectableItem(selected = false, onClick = { open = false; onIntent(action.intent) }) { Text(action.label) }
                }
            }
        }
    }
}

/** The vertical line and the one indent step of everything under a row. */
@Composable
internal fun IndentedBody(content: @Composable () -> Unit) {
    val color = lineColor
    // drawBehind rather than a Box with IntrinsicSize.Min: combo boxes do not answer intrinsic measurements.
    Column(
        Modifier.fillMaxWidth()
            .padding(bottom = 4.dp)
            .drawBehind {
                val x = (FormIndent - 8.dp).toPx()
                drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
            }
            .padding(start = FormIndent, end = 8.dp),
    ) { content() }
}

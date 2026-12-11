package me.tbsten.katachi.intellij.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.ListUi
import me.tbsten.katachi.intellij.presentation.RowBodyUi
import me.tbsten.katachi.intellij.presentation.SetRowUi
import me.tbsten.katachi.intellij.presentation.TemplateRowUi
import org.jetbrains.jewel.ui.component.Text

/**
 * One template: the header line, and under it the form, the cause, the progress or the result.
 * A highlighted row ([TemplateRowUi.highlight]) scrolls its header into view once per request,
 * clear of the pinned module band; [reveal] remembers which requests the list already served.
 */
@Composable
internal fun TemplateRow(
    row: TemplateRowUi,
    list: ListUi,
    focus: ListFocusController,
    reveal: RevealTracker,
    onIntent: (KatachiIntent) -> Unit,
) {
    val bringIntoView = remember { BringIntoViewRequester() }
    // Scroll a form that just opened fully into view, but not the ones open on the first frame.
    var wasOpen by remember { mutableStateOf(row.body is RowBodyUi.Form) }
    val isOpen = row.body is RowBodyUi.Form
    LaunchedEffect(isOpen) {
        if (isOpen && !wasOpen) bringIntoView.bringIntoView()
        wasOpen = isOpen
    }
    val headerIntoView = remember { BringIntoViewRequester() }
    var headerSize by remember { mutableStateOf(IntSize.Zero) }
    val bandRoom = with(LocalDensity.current) { RevealTopRoom.toPx() }
    LaunchedEffect(row.highlight) {
        val request = row.highlight ?: return@LaunchedEffect
        // A row composed in the same frame as the request (a tool window created by it, a list just
        // loaded) is not placed yet, and bringing an unplaced node into view does nothing.
        val size = snapshotFlow { headerSize }.first { it != IntSize.Zero }
        withFrameNanos { }
        if (!reveal.take(request)) return@LaunchedEffect
        // Room above the header, so that a module band pinned to the top does not cover it.
        headerIntoView.bringIntoView(Rect(0f, -bandRoom, size.width.toFloat(), size.height.toFloat()))
    }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(bringIntoView)) {
        RowHeader(
            row,
            list,
            focus,
            onIntent,
            Modifier.bringIntoViewRequester(headerIntoView).onSizeChanged { headerSize = it },
        )
        row.set?.let { SetMembers(row, it) }
        row.body?.let { body ->
            IndentedBody {
                when (body) {
                    is RowBodyUi.Form -> InlineForm(body.form, list, focus, onIntent)
                    is RowBodyUi.Cause -> CauseLines(body.lines)
                    is RowBodyUi.Running -> RunningLines(body)
                    is RowBodyUi.Result -> ResultLines(body.result, onIntent)
                }
            }
        }
    }
}

/** How far above a revealed header the list scrolls: the pinned module band's height, and a little. */
internal val RevealTopRoom = 32.dp

/** The members' titles of a template set, on a line of their own under the header; all of them in the tooltip. */
@Composable
private fun SetMembers(row: TemplateRowUi, set: SetRowUi) {
    val line = set.memberLine ?: return
    WithTooltip(set.memberTooltip.orEmpty(), Modifier.fillMaxWidth().padding(start = FormIndent)) {
        Text(
            line,
            color = faintText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(KatachiTestTags.setMembers(row.id)),
        )
    }
}

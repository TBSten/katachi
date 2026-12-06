package me.tbsten.katachi.intellij.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.presentation.FieldUi
import org.jetbrains.jewel.ui.component.Checkbox
import org.jetbrains.jewel.ui.component.Text

/** Roughly how wide one character of a parameter name is, to tell whether it fits its label column. */
private const val LABEL_CHAR_WIDTH_DP = 8.2f

/** The label column of a wide form; narrower forms use a smaller one. */
internal val WideLabelWidth = 120.dp

/** What a field keeps free at its right edge (the ▸ and 🔗 slots); a form's other rows keep it too, to line up. */
internal val FieldTrailingWidth = ToggleSlot + LinkSlot

/**
 * What a field reports. The tool window turns each call into its `KatachiIntent`, the generate
 * dialog into its `GenerateDialogIntent`; the field itself knows neither, nor the list's focus.
 *
 * ```kotlin
 * val callbacks = object : ParameterFieldCallbacks {
 *     override fun onInput(field: FieldId, value: String) = viewModel.dispatch(Input(field.parameterName, value))
 *     override fun onToggleMultiline(field: FieldId) = Unit
 *     override fun onRelink(field: FieldId) = Unit
 * }
 * ```
 */
internal interface ParameterFieldCallbacks {
    fun onInput(field: FieldId, value: String)

    fun onToggleMultiline(field: FieldId)

    fun onRelink(field: FieldId)

    /** Enter in a field that takes the key for itself (a capture's candidate field) with nothing to pick: the screen generates if it can. */
    fun onSubmit(field: FieldId) = Unit
}

/**
 * One line of the form: label (with `*` when required), the widget of its type, 🔗, and under it
 * the error (spec 03 "入力部品は型で決める"). [fieldModifier] is the host's focus and key handling
 * of the widget: the tool window's `Modifier.listFocus(...)`, the dialog's `FocusRequester`.
 *
 * ```kotlin
 * ParameterField(field, labelWidth = 120.dp, callbacks, fieldModifier = Modifier.focusRequester(requester))
 * ```
 */
@Composable
internal fun ParameterField(field: FieldUi, labelWidth: Dp?, callbacks: ParameterFieldCallbacks, fieldModifier: Modifier = Modifier) {
    if (field is FieldUi.Collapsed) {
        CollapsedField(field)
        return
    }
    val label = if (field.isRequired) "${field.label} *" else field.label
    val focusModifier = fieldModifier.testTag(KatachiTestTags.field(field.id))
    val below: @Composable () -> Unit = {
        (field as? FieldUi.Text)?.hint?.let { Text(it, color = faintText, modifier = Modifier.testTag(KatachiTestTags.hint(field.id))) }
        (field as? FieldUi.Text)?.suggestions?.newDirectoryNote?.let { Text(it, color = faintText, modifier = Modifier.testTag(KatachiTestTags.newDirectoryNote(field.id))) }
        errorOf(field)?.let { Text(it, color = errorText) }
    }
    // A name longer than the label column goes above its field rather than being cut.
    val sideWidth = labelWidth?.takeIf { label.length <= (it.value / LABEL_CHAR_WIDTH_DP).toInt() }
    if (sideWidth != null) {
        Row(verticalAlignment = Alignment.Top) {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(sideWidth).padding(top = 6.dp, end = 6.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FieldWidget(field, focusModifier, callbacks)
                below()
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FieldWidget(field, focusModifier, callbacks)
            below()
        }
    }
}

private fun errorOf(field: FieldUi): String? = when (field) {
    is FieldUi.Text -> field.error
    is FieldUi.Choice -> field.error
    is FieldUi.Bool, is FieldUi.Collapsed -> null
}

/** The widget and the link slot on one line. */
@Composable
private fun FieldWidget(field: FieldUi, focusModifier: Modifier, callbacks: ParameterFieldCallbacks) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            when (field) {
                is FieldUi.Text -> TextInput(field, focusModifier, callbacks)
                is FieldUi.Bool -> Checkbox(
                    checked = field.checked,
                    onCheckedChange = { callbacks.onInput(field.id, it.toString()) },
                    modifier = focusModifier,
                )
                is FieldUi.Choice -> ChoiceInput(field, focusModifier, callbacks)
                is FieldUi.Collapsed -> Unit
            }
        }
        if (field !is FieldUi.Bool) MultilineToggle(field, callbacks)
        LinkIcon(field.id, linkOf(field), callbacks)
    }
}

/** A parameter of an untaken branch: one grey line after a dotted mark, input kept (E-08). */
@Composable
private fun CollapsedField(field: FieldUi.Collapsed) {
    val color = faintText
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.padding(start = 4.dp).size(width = 2.dp, height = 14.dp)) {
            drawLine(
                color,
                Offset(size.width / 2, 0f),
                Offset(size.width / 2, size.height),
                strokeWidth = size.width,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx())),
            )
        }
        Text(field.label, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

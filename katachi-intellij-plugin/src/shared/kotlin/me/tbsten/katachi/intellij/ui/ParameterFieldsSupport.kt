package me.tbsten.katachi.intellij.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.presentation.FieldUi
import me.tbsten.katachi.intellij.presentation.LinkUi
import org.jetbrains.jewel.ui.Outline
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.ListComboBox
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextArea
import org.jetbrains.jewel.ui.component.TextField
import org.jetbrains.jewel.ui.icons.AllIconsKeys

/** The ▸ of String fields; other fields keep the slot empty so that right edges line up. */
internal val ToggleSlot = 16.dp

/** The tallest a multi-line String field grows before it scrolls. */
internal val MultilineMaxHeight = 160.dp

/** 🔗 / unlink always takes this slot, so linked and unlinked fields line up. */
internal val LinkSlot = 18.dp

internal fun linkOf(field: FieldUi): LinkUi = when (field) {
    is FieldUi.Text -> field.link
    is FieldUi.Choice -> field.link
    is FieldUi.Bool -> field.link
    is FieldUi.Collapsed -> LinkUi.None
}

@Composable
internal fun TextInput(field: FieldUi.Text, focusModifier: Modifier, callbacks: ParameterFieldCallbacks) {
    val state = rememberSyncedTextFieldState(field.value) { callbacks.onInput(field.id, it) }
    val outline = if (field.error != null) Outline.Error else Outline.None
    val placeholder: (@Composable () -> Unit)? = field.placeholder?.let { text -> { Text(text, color = faintText, maxLines = 1) } }
    Row(verticalAlignment = Alignment.Top) {
        if (field.suggestions != null) {
            CandidateField(field.id, state, field.suggestions, focusModifier.weight(1f), outline, onSubmit = { callbacks.onSubmit(field.id) })
        } else if (field.isMultiline == true) {
            // Jewel's TextArea scrolls inside itself and fails when measured with an unbounded
            // height, so it always gets an upper bound; longer text scrolls within the area.
            TextArea(state = state, modifier = focusModifier.weight(1f).heightIn(min = 56.dp, max = MultilineMaxHeight), outline = outline, placeholder = placeholder)
        } else {
            TextField(
                state = state,
                modifier = focusModifier.weight(1f),
                outline = outline,
                placeholder = placeholder,
                keyboardOptions = if (field.isNumber) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            )
        }
    }
}

/**
 * `>` widens a String field to several lines (spec 03), with a tooltip saying which way it goes;
 * an empty slot for the other types.
 */
@Composable
internal fun MultilineToggle(field: FieldUi, callbacks: ParameterFieldCallbacks) {
    Box(Modifier.width(ToggleSlot), contentAlignment = Alignment.Center) {
        val text = field as? FieldUi.Text ?: return@Box
        val multiline = text.isMultiline ?: return@Box
        WithTooltip(text.multilineTooltip) {
            Icon(
                if (multiline) AllIconsKeys.General.ChevronDown else AllIconsKeys.General.ChevronRight,
                contentDescription = text.multilineTooltip,
                modifier = Modifier.size(14.dp).clickable { callbacks.onToggleMultiline(field.id) }.testTag(KatachiTestTags.multiline(field.id)),
            )
        }
    }
}

@Composable
internal fun ChoiceInput(field: FieldUi.Choice, focusModifier: Modifier, callbacks: ParameterFieldCallbacks) {
    // Without a value the combo starts on "choose one", which disappears once a value is picked.
    val hasValue = field.selectedIndex >= 0
    val items = if (hasValue) field.options else listOf(field.placeholder) + field.options
    ListComboBox(
        items = items,
        selectedIndex = if (hasValue) field.selectedIndex else 0,
        onSelectedItemChange = { index ->
            val value = if (hasValue) field.options.getOrNull(index) else field.options.getOrNull(index - 1)
            value?.let { callbacks.onInput(field.id, it) }
        },
        modifier = focusModifier.fillMaxWidth(),
        outline = if (field.error != null) Outline.Error else Outline.None,
    )
}

@Composable
internal fun LinkIcon(id: FieldId, link: LinkUi, callbacks: ParameterFieldCallbacks) {
    Box(Modifier.width(LinkSlot), contentAlignment = Alignment.CenterEnd) {
        when (link) {
            LinkUi.None -> Spacer(Modifier.size(14.dp))
            LinkUi.Linked -> LinkGlyph(linked = true)
            is LinkUi.Unlinked -> LinkGlyph(linked = false, modifier = Modifier.clickable { callbacks.onRelink(id) })
        }
    }
}

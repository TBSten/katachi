package me.tbsten.katachi.intellij.ui.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import me.tbsten.katachi.intellij.ui.ParameterField
import me.tbsten.katachi.intellij.ui.ParameterFieldCallbacks
import me.tbsten.katachi.intellij.ui.errorText
import me.tbsten.katachi.intellij.ui.faintText
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.VerticallyScrollableContainer

// The parts of the generate dialog under its selects: the notice about the list, the form and the target path.

@Composable
internal fun DialogListNotice(notice: ListNoticeUi, state: GenerateDialogUiState, strings: GenerateDialogStrings) {
    val text = when (notice) {
        is ListNoticeUi.TemplateReplaced -> strings.templateRemoved(notice.switchedTo)
        ListNoticeUi.NoCandidates -> strings.noTemplates
    }
    val color = if (notice == ListNoticeUi.NoCandidates && state.templateOptions.isEmpty()) errorText else faintText
    Text(text, color = color, modifier = Modifier.fillMaxWidth().testTag(KatachiTestTags.DIALOG_LIST_NOTICE))
}

/** The fields, scrolling on their own so that the rest of the dialog keeps its place. */
@Composable
internal fun DialogForm(
    state: GenerateDialogUiState,
    labelWidth: Dp?,
    callbacks: ParameterFieldCallbacks,
    initialFocusField: FieldId?,
    initialFocus: FocusRequester,
    modifier: Modifier,
) {
    if (state.fields.isEmpty()) return
    val scroll = rememberScrollState()
    VerticallyScrollableContainer(scrollState = scroll, modifier = modifier.fillMaxWidth().testTag(KatachiTestTags.DIALOG_FORM)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            state.fields.forEach { field ->
                val fieldModifier = if (field.id == initialFocusField) Modifier.focusRequester(initialFocus) else Modifier
                ParameterField(field, labelWidth, callbacks, fieldModifier)
            }
        }
    }
}

/** The path the inputs produce, under it the notice about what is there already, and a refused generation. */
@Composable
internal fun DialogTargetPath(state: GenerateDialogUiState, strings: GenerateDialogStrings, labelWidth: Dp?) {
    LabeledContent(strings.targetPathLabel, labelWidth) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.fillMaxWidth().testTag(KatachiTestTags.DIALOG_TARGET_PATH).semantics { text = AnnotatedString(state.targetPath) }) {
                Text(state.targetPath, modifier = Modifier.fillMaxWidth().clearAndSetSemantics { })
            }
            state.targetNotice?.let { notice ->
                val (text, color) = when (notice) {
                    TargetNoticeUi.WillCreate -> strings.targetNew to faintText
                    TargetNoticeUi.WillOverwriteEmpty -> strings.targetEmpty to faintText
                    TargetNoticeUi.CannotOverwrite -> strings.targetHasContent to errorText
                }
                Text(text, color = color, modifier = Modifier.fillMaxWidth().testTag(KatachiTestTags.DIALOG_TARGET_NOTICE))
            }
            state.refusal?.let {
                Text(strings.generateRefused(it), color = errorText, modifier = Modifier.fillMaxWidth().testTag(KatachiTestTags.DIALOG_REFUSAL))
            }
        }
    }
}

package me.tbsten.katachi.intellij.presentation

internal sealed interface FieldUi {
    val id: FieldId
    val label: String
    val isRequired: Boolean

    data class Text(
        override val id: FieldId,
        override val label: String,
        override val isRequired: Boolean,
        val value: String,
        /** The default shown faint in the empty field, placeholders replaced. */
        val placeholder: String?,
        val isNumber: Boolean,
        val error: String?,
        val link: LinkUi,
        /** `null` for Int fields, which have no multi-line mode. */
        val isMultiline: Boolean?,
        /** What the `>` next to the field does: "enter on several lines" / "back to one line". */
        val multilineTooltip: String?,
        /** A faint note under the field; a capture's says where its value goes. */
        val hint: String? = null,
        /** `null` is the plain text field; a capture with candidates is a combo box (design 3.4). */
        val suggestions: SuggestionsUi? = null,
    ) : FieldUi

    data class Bool(
        override val id: FieldId,
        override val label: String,
        val checked: Boolean,
        val link: LinkUi,
    ) : FieldUi {
        override val isRequired: Boolean get() = false
    }

    data class Choice(
        override val id: FieldId,
        override val label: String,
        override val isRequired: Boolean,
        val options: List<String>,
        /** `-1` shows [placeholder] ("choose one"). */
        val selectedIndex: Int,
        val placeholder: String,
        val error: String?,
        val link: LinkUi,
    ) : FieldUi

    /** A parameter of an untaken branch: one grey line, its input kept but not sent (E-08). */
    data class Collapsed(override val id: FieldId, override val label: String) : FieldUi {
        override val isRequired: Boolean get() = false
    }
}

internal data class RowResultUi(
    val files: List<ResultFileUi>,
    val message: List<String>,
    val isError: Boolean,
    val actions: List<ActionUi>,
    val details: DetailsUi?,
)

internal data class ResultFileUi(val name: String, val badge: String, val note: String?, val open: KatachiIntent?)

internal sealed interface FooterUi {
    data class Form(
        /** The first reason Generate is disabled; pressing it reveals the field when there is one. */
        val reason: String?,
        val reasonTarget: FieldId?,
        val onExistingLabel: String,
        val onExistingOptions: List<ActionUi>,
        val onExistingIndex: Int,
        val overwriteWarning: String?,
        val generate: ActionUi,
        val generateEnabled: Boolean,
        val generateTooltip: String?,
    ) : FooterUi

    data class Generating(val label: String, val progress: Float?, val cancel: ActionUi) : FooterUi

    data class Result(val summary: String, val isComplete: Boolean, val undo: String?, val actions: List<ActionUi>) : FooterUi
}

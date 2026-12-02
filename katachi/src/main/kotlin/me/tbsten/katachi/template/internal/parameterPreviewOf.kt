package me.tbsten.katachi.template.internal

import me.tbsten.katachi.dsl.internal.DeclaredTemplateParameter
import me.tbsten.katachi.dsl.internal.LayoutCaptures
import me.tbsten.katachi.dsl.internal.fillCapturedPath
import me.tbsten.katachi.dsl.internal.TemplateParameterType
import me.tbsten.katachi.template.TemplateFilePreview
import me.tbsten.katachi.template.TemplateParameterKind
import me.tbsten.katachi.template.TemplateParameterPreview

internal fun parameterPreviewOf(parameter: DeclaredTemplateParameter): TemplateParameterPreview {
    val (value, source) = previewValueOf(parameter)
    return TemplateParameterPreview(
        name = parameter.name,
        kind = kindOf(parameter.type),
        typeName = parameter.type.label,
        default = parameter.default?.let(::argSpellingOf),
        acceptedValues = parameter.type.acceptedValues,
        isRequired = parameter.default == null,
        previewValue = value,
        previewValueSource = source,
    )
}

private fun kindOf(type: TemplateParameterType<*>): TemplateParameterKind = when (type) {
    TemplateParameterType.StringType -> TemplateParameterKind.StringParameter
    TemplateParameterType.BooleanType -> TemplateParameterKind.BooleanParameter
    TemplateParameterType.IntType -> TemplateParameterKind.IntParameter
    is TemplateParameterType.EnumType<*> -> TemplateParameterKind.EnumParameter
}

internal fun filePreviewOf(
    template: DeclaredTemplate,
    preview: PreviewValues,
    content: String,
    captureValues: Map<String, String> = emptyMap(),
): TemplateFilePreview {
    val entry = template.entries.first()
    // See TemplateGeneration.templateFileFor's identical read: `templateCaptures`, not
    // `.captureVariants.firstOrNull()`, is what is guaranteed to be this template's own variant
    // when this path folded two declarations into one entry.
    val variant = entry.templateCaptures ?: entry.captureVariants.firstOrNull() ?: LayoutCaptures.NONE
    val pattern = fillCapturedPath(entry.path, variant, ::placeholderOf)
    val path = when {
        captureValues.isEmpty() -> pattern
        // A plain occurrence reads the value a template set's `arg` gave it; a derived one is
        // still the placeholder, since katachi derives it from that value.
        else -> fillCapturedPath(entry.path, variant) { capture ->
            if (capture.transform == null) captureValues[capture.name] ?: placeholderOf(capture) else placeholderOf(capture)
        }
    }
    return TemplateFilePreview(
        pattern = pattern,
        fileName = pattern.substringAfterLast('/'),
        path = path,
        captures = variant.names,
        parameters = preview.parameters.map { it.name },
        content = content,
    )
}

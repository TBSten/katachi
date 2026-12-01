package me.tbsten.katachi.template.internal

import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.dsl.internal.LayoutCaptures
import me.tbsten.katachi.dsl.internal.PathCapture
import me.tbsten.katachi.dsl.internal.fillCapturedSegments
import me.tbsten.katachi.dsl.internal.placeholder
import me.tbsten.katachi.template.TemplateCaptureKind
import me.tbsten.katachi.template.TemplateCapturePreview

internal fun filledValueOf(capture: PathCapture, values: Map<String, String>): String? =
    values[capture.name]?.let { value -> capture.transform?.apply?.invoke(value) ?: value }

internal fun placeholderOf(capture: PathCapture): String = capture.placeholder()

internal fun capturePreviewsOf(entries: List<LayoutEntry>): List<TemplateCapturePreview> {
    // Keyed by what a preview says rather than by the preview: the public class declares no `equals`.
    val previews = LinkedHashMap<List<Any?>, TemplateCapturePreview>()
    fun add(preview: TemplateCapturePreview) {
        val key = listOf(preview.name, preview.kind, preview.pattern, preview.position, preview.wildcardIndex, preview.transform)
        previews.putIfAbsent(key, preview)
    }
    for (entry in entries) {
        if (entry.kind != LayoutEntryKind.File || entry.synthetic) continue
        for (variant in entry.captureVariants) {
            for (capture in variant.pathCaptures) {
                add(
                    TemplateCapturePreview(
                        name = capture.name,
                        kind = TemplateCaptureKind.PathCapture,
                        pattern = entry.path,
                        position = capture.segmentIndex,
                        segment = segmentPatternOf(entry, variant, capture.segmentIndex),
                        wildcardIndex = capture.wildcardIndex,
                        transform = capture.transform?.spelling,
                    ),
                )
            }
        }
    }
    return previews.values.toList()
}

private fun segmentPatternOf(entry: LayoutEntry, variant: LayoutCaptures, segmentIndex: Int): String {
    val onSegment = variant.pathCaptures.filter { it.segmentIndex == segmentIndex }
    return fillCapturedSegments(entry.path, onSegment) { placeholderOf(it) }.getOrNull(segmentIndex)
        ?: entry.path.split('/').getOrNull(segmentIndex).orEmpty()
}

internal fun placeholderOf(name: String): String = "\$" + "{" + name + "}"

internal fun argSpellingOf(value: Any): String = when (value) {
    is Enum<*> -> value.name
    else -> value.toString()
}

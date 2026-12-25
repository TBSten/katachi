package me.tbsten.katachi.check.internal

import me.tbsten.katachi.check.CaptureMismatch
import me.tbsten.katachi.check.CaptureOccurrence
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.internal.CaptureMismatchDetail
import me.tbsten.katachi.dsl.internal.fillCaptures
import me.tbsten.katachi.dsl.internal.placeholder

internal fun captureMismatchViolation(path: String, entry: LayoutEntry, mismatch: CaptureMismatchDetail): CaptureMismatch =
    CaptureMismatch(
        path = path,
        role = entry.role,
        declaredAt = entry.declaredAt,
        pattern = fillCaptures(entry.path, mismatch.variant.pathCaptures) { it.placeholder() },
        occurrences = mismatch.occurrences.map {
            CaptureOccurrence(name = it.name, transform = it.transform?.spelling, level = it.level, value = it.value, expected = it.expected)
        },
        expectedPath = mismatch.expectedPath,
    )

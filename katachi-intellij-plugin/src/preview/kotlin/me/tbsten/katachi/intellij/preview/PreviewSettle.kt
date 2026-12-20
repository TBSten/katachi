package me.tbsten.katachi.intellij.preview

import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Draws frames until two in a row encode to the same PNG, and returns that PNG. After a click the popup
 * settles over a few frames, and how many depends on the machine (KATACHI-378: one image differed on CI
 * only), so a fixed frame count is not enough. Gives up after [MAX_SETTLE_FRAMES] and returns the last one.
 */
internal fun settledPng(frame: () -> Image): ByteArray {
    var previous = frame().encodeToData(EncodedImageFormat.PNG)!!.bytes
    repeat(MAX_SETTLE_FRAMES) {
        val current = frame().encodeToData(EncodedImageFormat.PNG)!!.bytes
        if (current.contentEquals(previous)) return current
        previous = current
    }
    return previous
}

private const val MAX_SETTLE_FRAMES = 30

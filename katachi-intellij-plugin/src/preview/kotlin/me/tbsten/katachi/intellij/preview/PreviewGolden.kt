package me.tbsten.katachi.intellij.preview

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs

/**
 * The comparison of `verifyPreview`: the PNGs rendered now against the golden, which is what the
 * base commit renders on the same machine (renderPreviewBase draws it in a git worktree; nothing is committed).
 *
 * Pure JVM, like [PreviewChecks]: `test` reaches it through `sourceSets["preview"].output`.
 */
object PreviewGolden {
    /** The result of verify: changed = bytes differ, new = not in the golden, missing = only in the golden. */
    data class GoldenDiff(
        val changed: List<String>,
        val new: List<String>,
        val missing: List<String>,
    ) {
        fun isEmpty(): Boolean = changed.isEmpty() && new.isEmpty() && missing.isEmpty()
    }

    /**
     * verify: compares the rendered PNGs with the golden without touching it. A byte comparison,
     * which relies on rendering being byte-deterministic on the same machine.
     */
    fun diffAgainstGolden(outDir: File, goldenDir: File, expected: Set<String>): GoldenDiff {
        val goldenNames = goldenDir.listFiles()
            ?.filter { it.isFile && PreviewChecks.isManagedPng(it.name) }
            ?.map { it.name }?.toSet().orEmpty()
        val changed = expected.filter { name ->
            val golden = File(goldenDir, name)
            val actual = File(outDir, name)
            golden.isFile && actual.isFile && !samePicture(golden, actual)
        }.sorted()
        return GoldenDiff(
            changed = changed,
            new = (expected - goldenNames).sorted(),
            missing = (goldenNames - expected).sorted(),
        )
    }

    /**
     * The most one colour channel of a pixel may differ from the golden and still count as the same
     * picture. The base is drawn on the same machine, so the two are byte-identical unless the code
     * changed; this only absorbs the shades of the glyphs' edges that a dependency bump can move
     * (measured once between two macOS versions: up to 9 of 255 on 47 pixels across 306 PNGs). A real
     * change (text that moved or changed, a box that grew) differs by far more than this.
     */
    const val CHANNEL_TOLERANCE: Int = 16

    /** The colour [diffImage] paints a differing pixel with. */
    const val DIFF_COLOR: Int = 0xFFFF0050.toInt()

    /**
     * The picture of where [golden] and [actual] differ: a pixel past [CHANNEL_TOLERANCE] in [DIFF_COLOR],
     * every other pixel the golden's, faded to a light grey so the red stands out. As large as the
     * larger of the two; where only one of them has pixels counts as differing.
     */
    fun diffImage(golden: BufferedImage, actual: BufferedImage): BufferedImage {
        val width = maxOf(golden.width, actual.width)
        val height = maxOf(golden.height, actual.height)
        val out = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) for (x in 0 until width) {
            val inGolden = x < golden.width && y < golden.height
            val inActual = x < actual.width && y < actual.height
            out.setRGB(
                x, y,
                when {
                    !inGolden || !inActual -> DIFF_COLOR
                    differs(golden.getRGB(x, y), actual.getRGB(x, y)) -> DIFF_COLOR
                    else -> faded(golden.getRGB(x, y))
                },
            )
        }
        return out
    }

    private fun differs(p: Int, q: Int): Boolean =
        p != q && intArrayOf(24, 16, 8, 0).any { shift ->
            abs(((p ushr shift) and 0xFF) - ((q ushr shift) and 0xFF)) > CHANNEL_TOLERANCE
        }

    /** A light grey of the pixel's brightness: 0xB0 (black) to 0xF0 (white). */
    private fun faded(argb: Int): Int {
        val luma = (((argb ushr 16) and 0xFF) * 299 + ((argb ushr 8) and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000
        val v = 0xB0 + luma * 0x40 / 0xFF
        return (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    /** Byte-identical, or the same size with every channel of every pixel within [CHANNEL_TOLERANCE]. */
    fun samePicture(golden: File, actual: File): Boolean {
        if (golden.readBytes().contentEquals(actual.readBytes())) return true
        val a = ImageIO.read(golden) ?: return false
        val b = ImageIO.read(actual) ?: return false
        if (a.width != b.width || a.height != b.height) return false
        for (y in 0 until a.height) for (x in 0 until a.width) {
            if (differs(a.getRGB(x, y), b.getRGB(x, y))) return false
        }
        return true
    }
}

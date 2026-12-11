package me.tbsten.katachi.intellij.preview

import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs

/**
 * The golden of the preview (snapshots/preview): `verifyPreview` compares the rendered PNGs with it, `updatePreview` syncs it.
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
     * picture. Text drawn on another macOS (GitHub's runner against a laptop) differs only in the
     * shades of the glyphs' edges: up to 9 of 255 on 47 pixels across all 306 PNGs. A real change
     * (text that moved or changed, a box that grew) differs by far more than this.
     */
    const val CHANNEL_TOLERANCE: Int = 16

    /** Byte-identical, or the same size with every channel of every pixel within [CHANNEL_TOLERANCE]. */
    fun samePicture(golden: File, actual: File): Boolean {
        if (golden.readBytes().contentEquals(actual.readBytes())) return true
        val a = ImageIO.read(golden) ?: return false
        val b = ImageIO.read(actual) ?: return false
        if (a.width != b.width || a.height != b.height) return false
        for (y in 0 until a.height) for (x in 0 until a.width) {
            val p = a.getRGB(x, y)
            val q = b.getRGB(x, y)
            if (p == q) continue
            for (shift in intArrayOf(24, 16, 8, 0)) {
                if (abs(((p ushr shift) and 0xFF) - ((q ushr shift) and 0xFF)) > CHANNEL_TOLERANCE) return false
            }
        }
        return true
    }

    /** update: force-syncs the golden, deleting stale PNGs. Files it does not own (.gitkeep) stay. */
    fun syncGolden(outDir: File, goldenDir: File, expected: Set<String>) {
        goldenDir.mkdirs()
        goldenDir.listFiles()?.forEach { f ->
            if (f.isFile && PreviewChecks.isManagedPng(f.name) && f.name !in expected) f.delete()
        }
        expected.sorted().forEach { name ->
            File(outDir, name).copyTo(File(goldenDir, name), overwrite = true)
        }
    }
}

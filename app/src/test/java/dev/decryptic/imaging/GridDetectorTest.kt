package dev.decryptic.imaging

import dev.decryptic.Samples
import dev.decryptic.TestPages
import dev.decryptic.model.Cell
import dev.decryptic.model.Grid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.random.Random

class GridDetectorTest {

    /** Bilinear resize, standing in for a low-resolution, slightly blurry screenshot. */
    private fun resize(img: LumaImage, scale: Double): LumaImage {
        val w = (img.width * scale).toInt()
        val h = (img.height * scale).toInt()
        val out = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val sx = (x + 0.5) / scale - 0.5
            val sy = (y + 0.5) / scale - 0.5
            val x0 = floor(sx).toInt().coerceIn(0, img.width - 1)
            val y0 = floor(sy).toInt().coerceIn(0, img.height - 1)
            val x1 = min(x0 + 1, img.width - 1)
            val y1 = min(y0 + 1, img.height - 1)
            val fx = (sx - x0).coerceIn(0.0, 1.0)
            val fy = (sy - y0).coerceIn(0.0, 1.0)
            val v = img[x0, y0] * (1 - fx) * (1 - fy) + img[x1, y0] * fx * (1 - fy) +
                img[x0, y1] * (1 - fx) * fy + img[x1, y1] * fx * fy
            out[y * w + x] = v.toInt().toByte()
        }
        return LumaImage(w, h, out)
    }

    private fun near(a: IntRect, b: IntRect, tol: Int) =
        abs(a.left - b.left) <= tol && abs(a.top - b.top) <= tol && abs(a.right - b.right) <= tol && abs(a.bottom - b.bottom) <= tol

    @Test
    fun `finds the grid on a page and reads every block`() {
        val (img, truth) = TestPages.renderPage(Samples.hebrewPattern)
        val candidates = GridDetector.findCandidates(img)
        assertTrue("no candidates", candidates.isNotEmpty())
        assertTrue("best candidate ${candidates[0]} is not the grid $truth", near(candidates[0], truth, 8))

        val result = GridDetector.detect(img, candidates[0])!!
        assertEquals(11, result.rows)
        assertEquals(11, result.cols)
        assertEquals(Samples.hebrewPattern, result.pattern())
        assertTrue("confidence ${result.confidence}", result.confidence > 0.4f)
    }

    @Test
    fun `a loose crop with margins still finds the frame`() {
        val (img, truth) = TestPages.renderPage(Samples.hebrewPattern)
        val loose = IntRect(truth.left - 25, truth.top - 30, truth.right + 15, truth.bottom + 20)
        val result = GridDetector.detect(img, loose)!!
        assertEquals(Samples.hebrewPattern, result.pattern())
        assertTrue("${result.bounds} vs $truth", near(result.bounds, truth, 4))
    }

    @Test
    fun `works on a small blurry copy`() {
        val (page, _) = TestPages.renderPage(Samples.hebrewPattern)
        val img = resize(page, 0.45)
        val best = GridDetector.findCandidates(img).first()
        assertEquals(Samples.hebrewPattern, GridDetector.detect(img, best)!!.pattern())
    }

    @Test
    fun `other grid sizes`() {
        val pattern = listOf(
            "...#...#.....",
            ".#.#.#...#.#.",
            ".....#.#.....",
            ".#.#.....#.#.",
            "...#.#.#.#...",
            ".#.........#.",
            "...#.#.#.#...",
            ".#.#.....#.#.",
            ".....#.#.....",
            ".#.#...#.#.#.",
            ".....#...#...",
        )
        val (img, truth) = TestPages.renderPage(pattern, cell = 38)
        val result = GridDetector.detect(img, truth)!!
        assertEquals(11, result.rows)
        assertEquals(13, result.cols)
        assertEquals(pattern, result.pattern())
    }

    @Test
    fun `a size given by the user overrides the estimate`() {
        val (img, truth) = TestPages.renderPage(Samples.hebrewPattern)
        val result = GridDetector.detectWithSize(img, truth, 11, 11)!!
        assertEquals(Samples.hebrewPattern, result.pattern())
    }

    /**
     * Runs only when DECRYPTIC_SAMPLE_GRAY points at a real puzzle picture converted to raw 8-bit grey
     * (file name ending in _<width>x<height>.gray). Real newspaper pages are not part of the repo.
     */
    @Test
    fun `real sample image`() {
        val path = System.getenv("DECRYPTIC_SAMPLE_GRAY")
        assumeTrue(path != null && File(path).exists())
        val file = File(path!!)
        val (w, h) = Regex("""_(\d+)x(\d+)\.gray$""").find(file.name)!!.destructured
        val img = LumaImage(w.toInt(), h.toInt(), file.readBytes())
        val candidates = GridDetector.findCandidates(img)
        for (c in candidates) {
            val d = GridDetector.detect(img, c)
            println("candidate $c -> ${d?.rows}x${d?.cols} confidence=${d?.confidence}")
        }
        val result = GridDetector.detect(img, candidates.first())!!
        println("best: ${result.rows}x${result.cols} confidence=${result.confidence} bounds=${result.bounds}")
        result.pattern().forEach(::println)
        val expected = System.getenv("DECRYPTIC_SAMPLE_PATTERN")
        if (expected != null) assertEquals(expected.split(','), result.pattern())
    }
}

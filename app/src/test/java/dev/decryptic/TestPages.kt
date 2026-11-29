package dev.decryptic

import dev.decryptic.imaging.IntRect
import dev.decryptic.imaging.LumaImage
import dev.decryptic.model.Cell
import dev.decryptic.model.Grid
import java.io.File
import kotlin.math.min
import kotlin.random.Random

/** Synthetic newspaper pages for detector and screenshot tests. */
object TestPages {
    /** Minimal grayscale painter (java.awt is not available to Android unit tests). */
    class Canvas(val w: Int, val h: Int) {
        val px = ByteArray(w * h) { 255.toByte() }
        fun fill(x0: Int, y0: Int, x1: Int, y1: Int, v: Int) {
            for (y in maxOf(0, y0) until min(h, y1)) for (x in maxOf(0, x0) until min(w, x1)) px[y * w + x] = v.toByte()
        }
        /** Something text-like: a row of small dark marks. */
        fun text(x: Int, y: Int, chars: Int, size: Int, rnd: Random) {
            var cx = x
            repeat(chars) {
                val cw = size / 2 + rnd.nextInt(size / 3 + 1)
                if (rnd.nextInt(6) != 0) {
                    fill(cx, y, cx + 2, y + size, 20)
                    fill(cx, y + rnd.nextInt(size / 2 + 1), cx + cw - 1, y + rnd.nextInt(size / 2 + 1) + 2, 20)
                }
                cx += cw + 2
            }
        }
        fun image() = LumaImage(w, h, px)
    }

    /** A newspaper-like page: a mid-grey title bar, the grid with numbers, and text around it. */
    fun renderPage(
        pattern: List<String>,
        cell: Int = 46,
        pageW: Int = 920,
        pageH: Int = 1400,
        gridX: Int = 40,
        gridY: Int = 160,
    ): Pair<LumaImage, IntRect> {
        val rnd = Random(7)
        val c = Canvas(pageW, pageH)
        val rows = pattern.size
        val cols = pattern[0].length
        c.fill(gridX, 90, gridX + cell * cols, 140, 150) // coloured title bar, grey in luma
        for (i in 0 until 12) c.text(gridX + cell * cols + 20, 180 + i * 34, 18, 16, rnd)
        for (r in 0 until rows) for (col in 0 until cols) {
            if (pattern[r][col] == '#') c.fill(gridX + col * cell, gridY + r * cell, gridX + (col + 1) * cell, gridY + (r + 1) * cell, 15)
        }
        for (k in 0..cols) c.fill(gridX + k * cell - 1, gridY, gridX + k * cell + 1, gridY + rows * cell, 30)
        for (k in 0..rows) c.fill(gridX, gridY + k * cell - 1, gridX + cols * cell, gridY + k * cell + 1, 30)
        // Thick frame.
        c.fill(gridX - 2, gridY - 2, gridX + cols * cell + 2, gridY + 2, 0)
        c.fill(gridX - 2, gridY + rows * cell - 2, gridX + cols * cell + 2, gridY + rows * cell + 2, 0)
        c.fill(gridX - 2, gridY - 2, gridX + 2, gridY + rows * cell + 2, 0)
        c.fill(gridX + cols * cell - 2, gridY - 2, gridX + cols * cell + 2, gridY + rows * cell + 2, 0)
        // Clue numbers in the top-right corner of numbered cells.
        val grid = Grid.fromPattern(pattern, rightToLeft = true)
        for (r in 0 until rows) for (col in 0 until cols) {
            val n = grid.numberAt(Cell(r, col))
            if (n > 0) c.text(gridX + (col + 1) * cell - 5 - 7 * n.toString().length, gridY + r * cell + 4, n.toString().length, 10, rnd)
        }
        for (i in 0 until 10) c.text(gridX, gridY + rows * cell + 50 + i * 30, 40, 14, rnd)
        return c.image() to IntRect(gridX, gridY, gridX + cols * cell, gridY + rows * cell)
    }


    /**
     * Real puzzle pages, when DECRYPTIC_SAMPLE_GRAY lists them (raw grey files named ..._WxH.gray, separated
     * by the platform's path separator). Newspaper pages are not part of the repository.
     */
    fun realSamples(): List<Pair<String, LumaImage>> {
        val paths = System.getenv("DECRYPTIC_SAMPLE_GRAY") ?: return emptyList()
        return paths.split(File.pathSeparatorChar).map(::File).filter { it.exists() }.mapNotNull { file ->
            val (w, h) = Regex("""_(\d+)x(\d+)\.gray$""").find(file.name)?.destructured ?: return@mapNotNull null
            file.name to LumaImage(w.toInt(), h.toInt(), file.readBytes())
        }
    }

    fun realSample(): LumaImage? = realSamples().firstOrNull()?.second
}

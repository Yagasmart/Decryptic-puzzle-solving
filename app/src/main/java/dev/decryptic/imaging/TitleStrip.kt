package dev.decryptic.imaging

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Finds the printed title just above a crossword grid (e.g. a coloured bar "תרתי משמע מס' 2239"), so it
 * can be shown as a picture when the text can't be read. Works upwards from the grid: skips the blank
 * gap above the frame, then takes the band of ink up to the next blank gap. Returns null when nothing
 * title-like is close enough above the grid.
 */
object TitleStrip {
    /** Pixels darker than this count as ink (white paper is ~255; coloured title bars are well below). */
    private const val INK = 200

    fun find(img: LumaImage, grid: IntRect): IntRect? {
        val gh = grid.height
        if (gh <= 0 || grid.width <= 0) return null
        val x0 = max(0, grid.left)
        val x1 = min(img.width, grid.right)
        val width = x1 - x0
        if (width <= 0) return null
        val minInk = max(2, width / 200)
        fun inkIn(y: Int, from: Int = x0, to: Int = x1): Int {
            var n = 0
            for (x in from until to) if (img[x, y] < INK) n++
            return n
        }
        fun blank(y: Int) = inkIn(y) < minInk

        val maxGap = max(12, (gh * 0.15f).roundToInt())
        val minGap = max(4, (gh * 0.02f).roundToInt())
        val maxHeight = max(24, (gh * 0.2f).roundToInt())
        val minHeight = max(8, (gh * 0.03f).roundToInt())

        // 1. Skip the frame's soft edge and the white gap between the title and the grid.
        var y = grid.top - 1
        val frameEdge = grid.top - 4
        while (y >= 0 && (y > frameEdge || blank(y))) {
            if (grid.top - y > maxGap) return null
            y--
        }
        if (y < 0) return null
        val bottom = y + 1

        // 2. Take rows of ink until a clear blank gap; a title is a short band, not a whole picture.
        var top = y
        var blankRun = 0
        while (y >= 0) {
            if (blank(y)) {
                blankRun++
                if (blankRun >= minGap) break
            } else {
                blankRun = 0
                top = y
            }
            if (bottom - y > maxHeight) return null
            y--
        }
        if (bottom - top < minHeight) return null

        // 3. Trim sideways to where the ink is (allowing a little overhang past the grid).
        val reach = (grid.width * 0.05f).roundToInt()
        val sx0 = max(0, grid.left - reach)
        val sx1 = min(img.width, grid.right + reach)
        var left = sx1
        var right = sx0
        for (yy in top until bottom) for (x in sx0 until sx1) {
            if (img[x, yy] < INK) {
                if (x < left) left = x
                if (x + 1 > right) right = x + 1
            }
        }
        if (right <= left) return null
        val pad = max(2, (gh * 0.01f).roundToInt())
        return IntRect(left - pad, top - pad, right + pad, bottom + pad).clampTo(img.width, img.height)
    }
}

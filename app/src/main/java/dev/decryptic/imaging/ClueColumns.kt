package dev.decryptic.imaging

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Where the clue text is around a grid, as columns in reading order, ready for OCR.
 *
 * Newspaper puzzles print their clues in columns next to and below the grid. The page around the grid is
 * searched for vertical gutters (x ranges with no ink) to split it into columns. A column beside the grid
 * runs from the title down; a column under the grid starts below it. Rows with a coloured background
 * (banners such as "more puzzles inside") are ignored when looking for gutters and blanked before OCR.
 */
object ClueColumns {
    data class Layout(
        /** Columns in reading order (right to left for Hebrew), in image pixels. */
        val columns: List<IntRect>,
        /** Coloured banners (not clue text); paint them white before OCR. Only their own area: text beside them stays. */
        val banners: List<IntRect>,
    )

    private const val INK = 150
    private const val PAPER = 235

    /**
     * @param grid the grid's outer frame.
     * @param title the printed title above the grid, if found; the clue area starts at its top.
     * @param bottomLimit where the clue area must end, e.g. the top of the next puzzle's grid.
     */
    fun find(img: LumaImage, grid: IntRect, title: IntRect?, bottomLimit: Int, rightToLeft: Boolean): Layout {
        val w = img.width
        val cell = max(8, grid.height / 12)
        val top = max(0, title?.top ?: (grid.top - grid.height / 7))
        val bottom = min(img.height, max(grid.bottom + 1, bottomLimit))
        val margin = max(2, cell / 6)
        val gridZone = IntRect(grid.left - margin, min(top, grid.top) - margin, grid.right + margin, grid.bottom + margin)

        fun masked(x: Int, y: Int): Boolean =
            (y in gridZone.top until gridZone.bottom && x in gridZone.left until gridZone.right) ||
                (title != null && y in title.top until title.bottom && x in title.left until title.right)

        // 1. Banner rows: a coloured background (mid-tone, neither paper nor ink) across much of the page.
        //    Text on paper has mid-tones only at glyph edges, so it never gets close.
        val banner = BooleanArray(img.height)
        for (y in top until bottom) {
            var midTone = 0
            var counted = 0
            for (x in 0 until w step 2) {
                if (masked(x, y)) continue
                counted++
                val v = img[x, y]
                if (v in INK until PAPER) midTone++
            }
            banner[y] = counted >= w / 6 && midTone > counted * 0.35
        }
        // A line of text inside a banner can make a few of its rows look less coloured: close such gaps.
        val minBanner = max(4, cell / 5)
        var lastOn = -1
        for (y in top until bottom) {
            if (!banner[y]) continue
            if (lastOn >= 0 && y - lastOn in 2..minBanner) for (yy in lastOn + 1 until y) banner[yy] = true
            lastOn = y
        }
        // A banner is a band several rows tall; lone rows are just dense text and must stay.
        var runStart = -1
        for (y in top..bottom) {
            val on = y < bottom && banner[y]
            if (on && runStart < 0) runStart = y
            if (!on && runStart >= 0) {
                if (y - runStart < minBanner) for (yy in runStart until y) banner[yy] = false
                runStart = -1
            }
        }

        // 2. Ink per x over the whole clue area (beside and below the grid), ignoring the grid and banners.
        val ink = IntArray(w)
        var rows = 0
        for (y in top until bottom) {
            if (banner[y]) continue
            rows++
            for (x in 0 until w) if (img[x, y] < INK && !masked(x, y)) ink[x]++
        }
        if (rows == 0) return Layout(emptyList(), emptyList())

        // 3. Columns are x runs with ink, separated by gutters of at least minGutter blank pixels.
        // A gutter is truly blank; a column's ragged line ends still count as part of it.
        val minGutter = max(3, cell / 8)
        val speckle = 1
        val runs = mutableListOf<IntRange>()
        var start = -1
        var blank = 0
        for (x in 0..w) {
            val inked = x < w && ink[x] > speckle
            if (inked) {
                if (start < 0) start = x
                blank = 0
            } else if (start >= 0) {
                blank++
                if (blank >= minGutter || x == w) {
                    runs += start until (x - blank + 1)
                    start = -1
                    blank = 0
                }
            }
        }
        val minWidth = cell * 2
        val columns = runs.filter { it.last - it.first + 1 >= minWidth }.map { r ->
            val besideGrid = r.last < grid.left || r.first > grid.right
            val colTop = if (besideGrid) top else gridZone.bottom
            trimVertically(img, IntRect(max(0, r.first - 2), colTop, min(w, r.last + 3), bottom), banner)
        }.filterNotNull()

        val ordered = if (rightToLeft) columns.sortedByDescending { it.right } else columns.sortedBy { it.left }
        val banners = mutableListOf<IntRect>()
        var b = -1
        for (y in top..bottom) {
            val isBanner = y < bottom && banner[y]
            if (isBanner && b < 0) b = y
            if (!isBanner && b >= 0) {
                bannerExtent(img, b, y)?.let { banners += it }
                b = -1
            }
        }
        return Layout(ordered, banners)
    }

    /**
     * The x range a banner covers: the widest run of columns coloured in most of its rows. Text beside the
     * banner only has coloured (anti-aliased) pixels at glyph edges, so it doesn't extend the run.
     */
    private fun bannerExtent(img: LumaImage, top: Int, bottom: Int): IntRect? {
        val h = bottom - top
        val need = max(1, (h * 0.6f).roundToInt())
        val maxGap = max(3, h / 4)
        var best: IntRange? = null
        var start = -1
        var lastColoured = -1
        for (x in 0..img.width) {
            var coloured = false
            if (x < img.width) {
                var n = 0
                for (y in top until bottom) if (img[x, y] in INK until PAPER) n++
                coloured = n >= need
            }
            if (coloured) {
                if (start < 0 || x - lastColoured > maxGap) start = x
                lastColoured = x
                val run = start..x
                if (best == null || run.last - run.first > best.last - best.first) best = run
            }
        }
        val b = best ?: return null
        if (b.last - b.first < h) return null
        return IntRect(b.first, top, b.last + 1, bottom)
    }

    /** Shrinks a column to the rows that have ink (ignoring banner rows). */
    private fun trimVertically(img: LumaImage, r: IntRect, banner: BooleanArray): IntRect? {
        var first = -1
        var last = -1
        for (y in r.top until r.bottom) {
            if (banner[y]) continue
            var any = false
            for (x in r.left until r.right) if (img[x, y] < INK) { any = true; break }
            if (any) {
                if (first < 0) first = y
                last = y
            }
        }
        if (first < 0) return null
        val pad = 3
        return IntRect(r.left, max(r.top, first - pad), r.right, min(r.bottom, last + pad + 1))
    }

    /** How much to enlarge the crops so clue print is a size Tesseract reads well (tuned on newspaper pages). */
    fun ocrScale(grid: IntRect, rows: Int): Float {
        val cellHeight = grid.height / rows.toFloat()
        return (138f / cellHeight).coerceIn(1.5f, 4f).let { (it * 4).roundToInt() / 4f }
    }
}

package dev.decryptic.imaging

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Where the clue text is around a grid, as columns in reading order, ready for OCR.
 *
 * Hebrew newspaper puzzles (such as "תרתי משמע") print the across clues in a column to the right of the
 * grid; the down clues continue below them in that column and then in the columns under the grid. So:
 *  - the clue area ends at the first separator line under the grid (or the next puzzle's grid);
 *  - the right-hand column is whatever is printed beside the grid, measured on the grid's own rows where
 *    nothing else can interfere, and it runs from the title down to the end of the clue area;
 *  - the area under the grid, left of that column, is split into columns at its blank gutters.
 * Rows with a coloured background (banners such as "more puzzles inside") are ignored when looking for
 * gutters and painted out before OCR. Pages that don't fit this shape fall back to a general gutter search.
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
     * @param bottomLimit where the clue area must end at the latest, e.g. the top of the next puzzle's grid.
     */
    fun find(img: LumaImage, grid: IntRect, title: IntRect?, bottomLimit: Int, rightToLeft: Boolean): Layout {
        val cell = max(8, grid.height / 12)
        val top = max(0, title?.top ?: (grid.top - grid.height / 7))
        val limit = min(img.height, max(grid.bottom + 1, bottomLimit))
        val bottom = separatorBelow(img, grid, cell, limit) ?: limit
        val margin = max(2, cell / 6)
        val gridZone = IntRect(grid.left - margin, min(top, grid.top) - margin, grid.right + margin, grid.bottom + margin)
        fun masked(x: Int, y: Int): Boolean =
            (y in gridZone.top until gridZone.bottom && x in gridZone.left until gridZone.right) ||
                (title != null && y in title.top until title.bottom && x in title.left until title.right)

        val banner = bannerRows(img, top, bottom, cell, ::masked)
        val columns = (if (rightToLeft) besideAndBelow(img, grid, gridZone, top, bottom, cell, banner) else null)
            ?: generic(img, grid, gridZone, top, bottom, cell, banner, rightToLeft, ::masked)
        return Layout(columns, bannerRects(img, banner, top, bottom))
    }

    /** Clues right of the grid (across, then the start of down), then the columns under the grid. */
    private fun besideAndBelow(
        img: LumaImage, grid: IntRect, gridZone: IntRect, top: Int, bottom: Int, cell: Int, banner: BooleanArray,
    ): List<IntRect>? {
        val w = img.width
        // 1. The right-hand column: ink beside the grid, on the grid's rows only.
        val beside = IntArray(w)
        for (y in grid.top until grid.bottom) for (x in gridZone.right until w) if (img[x, y] < INK) beside[x]++
        val xs = (gridZone.right until w).filter { beside[it] >= 2 }
        if (xs.isEmpty() || xs.last() - xs.first() < cell * 2) return null
        // Below the grid the same column may reach a little further left (longer lines): widen it up to the
        // gutter that separates it from the next column, so no line ends get cut.
        val minGutter = max(3, cell / 8)
        val inkBelow = IntArray(w)
        for (y in gridZone.bottom until bottom) if (!banner[y]) for (x in 0 until xs.first()) if (img[x, y] < INK) inkBelow[x]++
        var left = xs.first()
        var blankRun = 0
        for (x in xs.first() - 1 downTo 0) {
            if (inkBelow[x] > 2) { left = x; blankRun = 0 } else if (++blankRun >= minGutter) break
        }
        val right = trimVertically(img, IntRect(max(0, left - 3), top, min(w, xs.last() + 4), bottom), banner)
            ?: return null

        // 2. Under the grid, left of that column: split at blank gutters (a stray mark or two allowed).
        val belowTop = gridZone.bottom
        val belowRight = max(0, right.left - 2)
        val ink = IntArray(w)
        var rows = 0
        for (y in belowTop until bottom) {
            if (banner[y]) continue
            rows++
            for (x in 0 until belowRight) if (img[x, y] < INK) ink[x]++
        }
        val below = if (rows == 0) emptyList() else {
            runsOfInk(ink, belowRight, 2, max(3, cell / 8))
                .filter { it.last - it.first + 1 >= cell * 2 }
                .mapNotNull { r -> trimVertically(img, IntRect(max(0, r.first - 2), belowTop, min(belowRight, r.last + 3), bottom), banner) }
                .sortedByDescending { it.right }
        }
        return listOf(right) + below
    }

    /** General case: gutters across the whole clue area (grid and title masked). */
    private fun generic(
        img: LumaImage, grid: IntRect, gridZone: IntRect, top: Int, bottom: Int, cell: Int, banner: BooleanArray,
        rightToLeft: Boolean, masked: (Int, Int) -> Boolean,
    ): List<IntRect> {
        val w = img.width
        val ink = IntArray(w)
        var rows = 0
        for (y in top until bottom) {
            if (banner[y]) continue
            rows++
            for (x in 0 until w) if (img[x, y] < INK && !masked(x, y)) ink[x]++
        }
        if (rows == 0) return emptyList()
        val columns = runsOfInk(ink, w, 1, max(3, cell / 8)).filter { it.last - it.first + 1 >= cell * 2 }.mapNotNull { r ->
            val besideGrid = r.last < grid.left || r.first > grid.right
            val colTop = if (besideGrid) top else gridZone.bottom
            trimVertically(img, IntRect(max(0, r.first - 2), colTop, min(w, r.last + 3), bottom), banner)
        }
        return if (rightToLeft) columns.sortedByDescending { it.right } else columns.sortedBy { it.left }
    }

    /** x runs where ink[x] > tolerance, split at gaps of at least minGutter. */
    private fun runsOfInk(ink: IntArray, width: Int, tolerance: Int, minGutter: Int): List<IntRange> {
        val runs = mutableListOf<IntRange>()
        var start = -1
        var blank = 0
        for (x in 0..width) {
            val inked = x < width && ink[x] > tolerance
            if (inked) {
                if (start < 0) start = x
                blank = 0
            } else if (start >= 0) {
                blank++
                if (blank >= minGutter || x == width) {
                    runs += start until (x - blank + 1)
                    start = -1
                    blank = 0
                }
            }
        }
        return runs
    }

    /**
     * The first separator line under the grid (such as the dotted rule before the next puzzle): a thin row
     * whose ink runs across nearly the whole page with only small gaps (dots), with little ink just above
     * and below. A row through text has wide gaps (between columns, at line ends), so it never qualifies.
     */
    fun separatorBelow(img: LumaImage, grid: IntRect, cell: Int, limit: Int): Int? {
        val w = img.width
        val maxGap = max(6, w / 90)
        fun inkShare(y: Int): Float {
            if (y < 0 || y >= img.height) return 0f
            var n = 0
            for (x in 0 until w step 2) if (img[x, y] < INK) n++
            return n / (w / 2f)
        }
        fun isRule(y: Int): Boolean {
            var first = -1
            var last = -1
            var widestGap = 0
            var gap = 0
            for (x in 0 until w) {
                if (img[x, y] < INK) {
                    if (first < 0) first = x else widestGap = max(widestGap, gap)
                    last = x
                    gap = 0
                } else {
                    gap++
                }
            }
            return first >= 0 && last - first >= w * 0.85f && widestGap <= maxGap
        }
        val near = max(5, cell / 8)
        for (y in grid.bottom + cell until limit) {
            val share = inkShare(y)
            if (share < 0.3f) continue
            if (inkShare(y - near) < share * 0.4f && inkShare(y + near) < share * 0.4f && isRule(y)) return y
        }
        return null
    }

    /** Rows with a coloured background (mid-tone, neither paper nor ink) across much of the page. */
    private fun bannerRows(img: LumaImage, top: Int, bottom: Int, cell: Int, masked: (Int, Int) -> Boolean): BooleanArray {
        val w = img.width
        val banner = BooleanArray(img.height)
        for (y in top until bottom) {
            var midTone = 0
            var counted = 0
            for (x in 0 until w step 2) {
                if (masked(x, y)) continue
                counted++
                if (img[x, y] in INK until PAPER) midTone++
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
        return banner
    }

    private fun bannerRects(img: LumaImage, banner: BooleanArray, top: Int, bottom: Int): List<IntRect> {
        val rects = mutableListOf<IntRect>()
        var b = -1
        for (y in top..bottom) {
            val isBanner = y < bottom && banner[y]
            if (isBanner && b < 0) b = y
            if (!isBanner && b >= 0) {
                bannerExtent(img, b, y)?.let { rects += it }
                b = -1
            }
        }
        return rects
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

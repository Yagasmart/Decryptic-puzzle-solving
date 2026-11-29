package dev.decryptic.imaging

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What the detector found inside a region: the grid size, its block cells and where its lines are. */
data class GridDetection(
    val rows: Int,
    val cols: Int,
    /** Row-major, column 0 is the leftmost column. */
    val blocks: List<Boolean>,
    /** x of each vertical line (cols + 1 values), in image pixels. */
    val colLines: List<Int>,
    /** y of each horizontal line (rows + 1 values), in image pixels. */
    val rowLines: List<Int>,
    /** 0..1, how clearly the grid lines stand out. Below ~0.25 the result is doubtful. */
    val confidence: Float,
) {
    val bounds: IntRect get() = IntRect(colLines.first(), rowLines.first(), colLines.last(), rowLines.last())

    fun pattern(): List<String> = (0 until rows).map { r ->
        (0 until cols).joinToString("") { c -> if (blocks[r * cols + c]) "#" else "." }
    }
}

/**
 * Finds crossword grids in a picture and reads their structure, with no network or ML model:
 *  1. [findCandidates] looks for large connected dark structures (the grid's lines and blocks) that are
 *     framed on all four sides.
 *  2. [detect] trims a region to the grid's outer border, finds the row and column count from the
 *     regular spacing of the grid lines, and marks cells whose centre is mostly dark as blocks.
 */
object GridDetector {
    const val MIN_CELLS = 3
    const val MAX_CELLS = 30

    /** Otsu's threshold, kept in a range that suits printed and on-screen puzzles. */
    fun threshold(img: LumaImage, region: IntRect = IntRect(0, 0, img.width, img.height)): Int {
        val hist = IntArray(256)
        val r = region.clampTo(img.width, img.height)
        val step = max(1, sqrt(r.area / 400_000.0).toInt())
        var total = 0
        for (y in r.top until r.bottom step step) for (x in r.left until r.right step step) {
            hist[img[x, y]]++; total++
        }
        if (total == 0) return 128
        var sum = 0.0
        for (i in 0 until 256) sum += i.toDouble() * hist[i]
        var sumB = 0.0
        var wB = 0
        var best = 0.0
        var threshold = 128
        for (t in 0 until 256) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t.toDouble() * hist[t]
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > best) { best = between; threshold = t }
        }
        return threshold.coerceIn(70, 190)
    }

    /** Regions that look like crossword grids, best first, in [img] pixels. */
    fun findCandidates(img: LumaImage, limit: Int = 6): List<IntRect> {
        val factor = max(1, (max(img.width, img.height) + 999) / 1000)
        val small = img.shrink(factor, darkest = true)
        val w = small.width
        val h = small.height
        val t = threshold(small)
        val dark = BooleanArray(w * h) { small.data[it].toInt() and 0xFF < t }

        val minSide = max(24, (min(w, h) * 0.12).toInt())
        val label = IntArray(w * h)
        val stack = IntArray(w * h)
        val boxes = mutableListOf<IntRect>()
        var next = 0
        for (start in 0 until w * h) {
            if (!dark[start] || label[start] != 0) continue
            next++
            var sp = 0
            stack[sp++] = start
            label[start] = next
            var minX = w; var minY = h; var maxX = -1; var maxY = -1; var count = 0
            while (sp > 0) {
                val p = stack[--sp]
                val x = p % w
                val y = p / w
                count++
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = x + dx
                    val ny = y + dy
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue
                    val q = ny * w + nx
                    if (dark[q] && label[q] == 0) { label[q] = next; stack[sp++] = q }
                }
            }
            val bw = maxX - minX + 1
            val bh = maxY - minY + 1
            if (bw < minSide || bh < minSide) continue
            val aspect = bw.toFloat() / bh
            if (aspect < 0.4f || aspect > 2.5f) continue
            val density = count.toFloat() / (bw * bh)
            if (density < 0.04f || density > 0.8f) continue
            val box = IntRect(minX, minY, maxX + 1, maxY + 1)
            if (frameCoverage(dark, w, box, next, label) < 0.55f) continue
            boxes += box
        }

        return boxes
            .sortedByDescending { it.area }
            .take(limit * 2)
            .map { b -> IntRect(b.left * factor, b.top * factor, b.right * factor, b.bottom * factor).clampTo(img.width, img.height) }
            .mapNotNull { box -> detect(img, box)?.let { box to candidateScore(it, box) } }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)
    }

    /**
     * Ranks candidates: clear, regular lines count most, size a little. Real grids have no row or column
     * that is all blocks and are mostly white; a grid that runs into a dark toolbar or picture fails that.
     */
    private fun candidateScore(d: GridDetection, box: IntRect): Double {
        var score = d.confidence.toDouble() * d.confidence * sqrt(box.area.toDouble())
        val fullRow = (0 until d.rows).any { r -> (0 until d.cols).all { c -> d.blocks[r * d.cols + c] } }
        val fullCol = (0 until d.cols).any { c -> (0 until d.rows).all { r -> d.blocks[r * d.cols + c] } }
        if (fullRow || fullCol) score *= 0.25
        if (d.blocks.count { it } > d.blocks.size * 0.55) score *= 0.5
        return score
    }

    /** Average share of each side of [box] that belongs to component [id] (grids are framed). */
    private fun frameCoverage(dark: BooleanArray, w: Int, box: IntRect, id: Int, label: IntArray): Float {
        val band = max(1, min(box.width, box.height) / 60)
        fun hit(x: Int, y: Int) = label[y * w + x] == id
        var top = 0; var bottom = 0
        for (x in box.left until box.right) {
            if ((0 until band).any { hit(x, box.top + it) }) top++
            if ((0 until band).any { hit(x, box.bottom - 1 - it) }) bottom++
        }
        var left = 0; var right = 0
        for (y in box.top until box.bottom) {
            if ((0 until band).any { hit(box.left + it, y) }) left++
            if ((0 until band).any { hit(box.right - 1 - it, y) }) right++
        }
        return (top + bottom).toFloat() / (2 * box.width) * 0.5f + (left + right).toFloat() / (2 * box.height) * 0.5f
    }

    /** Detects the grid inside [region], estimating the number of rows and columns. */
    fun detect(img: LumaImage, region: IntRect): GridDetection? = analyze(img, region, null, null)

    /** Reads the blocks of a grid whose size is known (e.g. corrected by the user). */
    fun detectWithSize(img: LumaImage, region: IntRect, rows: Int, cols: Int): GridDetection? =
        analyze(img, region, rows, cols)

    private fun analyze(img: LumaImage, region: IntRect, fixedRows: Int?, fixedCols: Int?): GridDetection? {
        val r0 = region.clampTo(img.width, img.height)
        if (r0.width < MIN_CELLS * 4 || r0.height < MIN_CELLS * 4) return null
        val t = threshold(img, r0)
        fun dark(x: Int, y: Int) = img[x, y] < t

        // 1. Trim the region to the grid's outer frame: the first and last rows/columns that are mostly dark.
        val colFrac = profile(r0, vertical = true, ::dark)
        val rowFrac = profile(r0, vertical = false, ::dark)
        val left = r0.left + firstAbove(colFrac, 0.5f, fromStart = true)
        val right = r0.left + firstAbove(colFrac, 0.5f, fromStart = false) + 1
        val top = r0.top + firstAbove(rowFrac, 0.5f, fromStart = true)
        val bottom = r0.top + firstAbove(rowFrac, 0.5f, fromStart = false) + 1
        val box = IntRect(left, top, right, bottom)
        if (box.width < MIN_CELLS * 4 || box.height < MIN_CELLS * 4) return null

        // 2. Count rows and columns from the spacing of the lines.
        val cols2 = profile(box, vertical = true, ::dark)
        val rows2 = profile(box, vertical = false, ::dark)
        val (cols, colScore) = if (fixedCols != null) fixedCols to spacingScore(cols2, fixedCols) else bestCount(cols2)
        val (rows, rowScore) = if (fixedRows != null) fixedRows to spacingScore(rows2, fixedRows) else bestCount(rows2)
        if (cols < 1 || rows < 1) return null
        val xs = refineLines(cols2, cols).map { it + box.left }
        val ys = refineLines(rows2, rows).map { it + box.top }

        // 3. A cell is a block when the middle of it is mostly dark.
        val blocks = ArrayList<Boolean>(rows * cols)
        for (r in 0 until rows) for (c in 0 until cols) {
            val cw = xs[c + 1] - xs[c]
            val ch = ys[r + 1] - ys[r]
            val x0 = xs[c] + cw / 4
            val x1 = max(x0 + 1, xs[c + 1] - cw / 4)
            val y0 = ys[r] + ch / 4
            val y1 = max(y0 + 1, ys[r + 1] - ch / 4)
            var d = 0
            var n = 0
            for (y in y0 until min(y1, img.height)) for (x in x0 until min(x1, img.width)) {
                if (dark(x, y)) d++
                n++
            }
            blocks += n > 0 && d * 2 > n
        }
        val confidence = min(colScore, rowScore).coerceIn(0f, 1f)
        return GridDetection(rows, cols, blocks, xs, ys, confidence)
    }

    /** Share of dark pixels in every column ([vertical]) or every row of [r]. */
    private fun profile(r: IntRect, vertical: Boolean, dark: (Int, Int) -> Boolean): FloatArray {
        return if (vertical) {
            FloatArray(r.width) { i ->
                var d = 0
                for (y in r.top until r.bottom) if (dark(r.left + i, y)) d++
                d.toFloat() / r.height
            }
        } else {
            FloatArray(r.height) { i ->
                var d = 0
                for (x in r.left until r.right) if (dark(x, r.top + i)) d++
                d.toFloat() / r.width
            }
        }
    }

    /** Index of the first (or last) value ≥ [level] within the outer third, else the edge itself. */
    private fun firstAbove(p: FloatArray, level: Float, fromStart: Boolean): Int {
        val limit = p.size / 3
        if (fromStart) {
            for (i in 0 until limit) if (p[i] >= level) return i
            return 0
        }
        for (i in p.size - 1 downTo p.size - limit) if (p[i] >= level) return i
        return p.size - 1
    }

    private fun bestCount(p: FloatArray): Pair<Int, Float> {
        var best = 0
        var bestScore = -1f
        for (n in MIN_CELLS..MAX_CELLS) {
            if (p.size / n.toFloat() < 6f) break
            val s = spacingScore(p, n)
            if (s > bestScore + 0.01f) { bestScore = s; best = n }
        }
        return best to bestScore
    }

    /**
     * How well [n] equal cells explain the profile: lines should be dark where cell borders are expected
     * (peak near each border) and no line should run through the inside of a cell (max of each interior).
     */
    private fun spacingScore(p: FloatArray, n: Int): Float {
        val s = p.size / n.toFloat()
        val win = max(1, (s * 0.15f).roundToInt())
        var peaks = 0f
        for (k in 1 until n) {
            val c = (k * s).roundToInt()
            peaks += maxIn(p, c - win, c + win)
        }
        var interiors = 0f
        for (k in 0 until n) {
            interiors += maxIn(p, (k * s + 0.22f * s).roundToInt(), ((k + 1) * s - 0.22f * s).roundToInt())
        }
        val peakMean = if (n > 1) peaks / (n - 1) else 1f
        return peakMean - interiors / n
    }

    private fun maxIn(p: FloatArray, from: Int, to: Int): Float {
        var m = 0f
        for (i in max(0, from)..min(p.size - 1, to)) if (p[i] > m) m = p[i]
        return m
    }

    /** Positions of the n + 1 lines: the box edges plus the darkest spot near each expected border. */
    private fun refineLines(p: FloatArray, n: Int): List<Int> {
        val s = p.size / n.toFloat()
        val win = max(1, (s * 0.25f).roundToInt())
        val out = ArrayList<Int>(n + 1)
        out += 0
        for (k in 1 until n) {
            val c = (k * s).roundToInt()
            var bestI = c
            var bestV = -1f
            for (i in max(out.last() + 2, c - win)..min(p.size - 2, c + win)) {
                // Prefer the spot nearest the expected position when values tie.
                val v = p[i] - kotlin.math.abs(i - c) * 1e-4f
                if (v > bestV) { bestV = v; bestI = i }
            }
            out += bestI
        }
        out += p.size
        return out
    }
}

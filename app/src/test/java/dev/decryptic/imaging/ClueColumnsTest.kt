package dev.decryptic.imaging

import dev.decryptic.Samples
import dev.decryptic.TestPages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.math.abs

class ClueColumnsTest {

    @Test
    fun `finds the column beside the grid and the text below it`() {
        // TestPages: grid at x 40..546, y 160..666; text lines beside it from x 566, and below it from x 40.
        val (img, grid) = TestPages.renderPage(Samples.hebrewPattern)
        val title = TitleStrip.find(img, grid)
        val layout = ClueColumns.find(img, grid, title, img.height, rightToLeft = true)
        assertEquals("${layout.columns}", 2, layout.columns.size)
        val (beside, below) = layout.columns
        assertTrue("$beside", beside.left in 556..572 && beside.top <= 180 && beside.bottom >= 560)
        assertTrue("$below", below.left in 30..46 && below.top >= 666 && below.right < 560)
    }

    /** With DECRYPTIC_SAMPLE_GRAY: each real page has a right column beside the grid and two columns under it. */
    @Test
    fun `real sample columns`() {
        val samples = TestPages.realSamples()
        assumeTrue(samples.isNotEmpty())
        for ((name, img) in samples) {
            println("== $name")
            checkRealColumns(img)
        }
    }

    private fun checkRealColumns(img: LumaImage) {
        val candidates = GridDetector.findCandidates(img)
        val grid = GridDetector.detect(img, candidates.first())!!.bounds
        val nextGrid = candidates.drop(1).map { it.top }.filter { it > grid.bottom }.minOrNull() ?: img.height
        val layout = ClueColumns.find(img, grid, TitleStrip.find(img, grid), nextGrid, rightToLeft = true)
        println("columns: ${layout.columns}\nbanners: ${layout.banners}")
        assertEquals("${layout.columns}", 3, layout.columns.size)
        val (right, middle, left) = layout.columns
        // Across (and the first down clues) beside the grid, from above it to below it.
        assertTrue("$right", right.left > grid.right && right.top < grid.top && right.bottom > grid.bottom)
        // Two down columns under the grid, right to left, side by side.
        assertTrue("$middle $left", middle.top >= grid.bottom && left.top >= grid.bottom && left.right <= middle.left)
        assertTrue("$middle", middle.right <= right.left)
        // The yellow "more puzzles" banner under the grid doesn't reach the right-hand column.
        assertTrue("${layout.banners}", layout.banners.all { it.right <= right.left })
        // The clues end at the dotted line, above the next puzzle.
        assertTrue("$right $nextGrid", layout.columns.all { it.bottom < nextGrid })
    }
}

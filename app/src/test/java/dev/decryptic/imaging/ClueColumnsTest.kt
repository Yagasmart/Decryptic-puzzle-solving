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

    /** With DECRYPTIC_SAMPLE_GRAY: the real page has a right column beside the grid and two columns under it. */
    @Test
    fun `real sample columns`() {
        val img = TestPages.realSample()
        assumeTrue(img != null)
        img!!
        val candidates = GridDetector.findCandidates(img)
        val grid = GridDetector.detect(img, candidates.first())!!.bounds
        val nextGrid = candidates.drop(1).map { it.top }.filter { it > grid.bottom }.minOrNull() ?: img.height
        val layout = ClueColumns.find(img, grid, TitleStrip.find(img, grid), nextGrid, rightToLeft = true)
        println("columns: ${layout.columns}\nbanners: ${layout.banners}")
        // The yellow "more puzzles" banner under the grid doesn't reach the right-hand column.
        assertTrue("${layout.banners}", layout.banners.isNotEmpty() && layout.banners.all { it.right < 600 })
        assertEquals(3, layout.columns.size)
        val (right, middle, left) = layout.columns
        fun near(a: Int, b: Int, tol: Int = 15) = abs(a - b) <= tol
        assertTrue("$right", near(right.left, 610) && near(right.right, 912) && right.top < 260 && right.bottom > 1120)
        assertTrue("$middle", near(middle.left, 325) && near(middle.right, 600) && middle.top > 822)
        assertTrue("$left", near(left.left, 30) && near(left.right, 300) && left.top > 822)
    }
}

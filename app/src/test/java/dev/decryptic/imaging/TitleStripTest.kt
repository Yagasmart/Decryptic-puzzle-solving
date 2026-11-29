package dev.decryptic.imaging

import dev.decryptic.Samples
import dev.decryptic.TestPages
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.math.abs

class TitleStripTest {

    @Test
    fun `finds the title bar above the grid`() {
        // TestPages draws a grey title bar at y = 90..140 over the grid's width, and the grid from y = 160.
        val (img, grid) = TestPages.renderPage(Samples.hebrewPattern)
        val title = TitleStrip.find(img, grid)
        assertNotNull(title)
        title!!
        assertTrue("$title", abs(title.top - 90) <= 6 && abs(title.bottom - 140) <= 6)
        assertTrue("$title", abs(title.left - grid.left) <= 8 && abs(title.right - grid.right) <= 8)
    }

    @Test
    fun `no title when the space above the grid is empty`() {
        val c = TestPages.Canvas(600, 700)
        c.fill(100, 300, 500, 302, 0) // just the grid's top frame line, nothing above it
        c.fill(100, 300, 102, 650, 0)
        assertNull(TitleStrip.find(c.image(), IntRect(100, 300, 500, 650)))
    }

    @Test
    fun `no title when a picture runs right up to the grid`() {
        val c = TestPages.Canvas(600, 700)
        c.fill(100, 0, 500, 296, 90) // a tall dark photo above the grid: not a title band
        assertNull(TitleStrip.find(c.image(), IntRect(100, 300, 500, 650)))
    }

    /** Runs only with DECRYPTIC_SAMPLE_GRAY (see GridDetectorTest): the printed title bar is at y ≈ 255..292. */
    @Test
    fun `real sample title`() {
        val img = TestPages.realSample()
        assumeTrue(img != null)
        val grid = GridDetector.detect(img!!, GridDetector.findCandidates(img).first())!!.bounds
        val title = TitleStrip.find(img, grid)
        println("title strip: $title (grid $grid)")
        assertNotNull(title)
        assertTrue("$title", title!!.top in 238..262 && title.bottom in 288..305)
    }
}

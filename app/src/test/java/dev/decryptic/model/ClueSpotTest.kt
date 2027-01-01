package dev.decryptic.model

import dev.decryptic.Samples
import dev.decryptic.model.Direction.ACROSS
import dev.decryptic.model.Direction.DOWN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where a clue is shown as printed: exactly when it was located, else between the located clues around it. */
class ClueSpotTest {
    private val grid = Samples.hebrewGrid
    private fun entry(n: Int, d: Direction) = grid.entry(EntryKey(n, d))!!
    private fun puzzle(vararg clues: Clue) = Samples.hebrewPuzzle().copy(clues = clues.toList())

    @Test
    fun `a located clue is shown exactly`() {
        val a = Area(0.7f, 0.10f, 1f, 0.12f)
        val p = puzzle(Clue(1, ACROSS, "עיר", "(5)", listOf(a)))
        assertEquals(ClueSpot(listOf(a), approximate = false), p.clueSpot(entry(1, ACROSS)))
    }

    @Test
    fun `a clue that wasn't read lies between its neighbours in the same column`() {
        // Across clues in print order: 1, 4, 7. Only 1 and 7 were read.
        val one = Area(0.7f, 0.10f, 1f, 0.12f)
        val seven = Area(0.7f, 0.16f, 1f, 0.18f)
        val p = puzzle(Clue(1, ACROSS, "א", areas = listOf(one)), Clue(7, ACROSS, "ג", areas = listOf(seven)))
        assertEquals(ClueSpot(listOf(Area(0.7f, 0.10f, 1f, 0.18f)), approximate = true), p.clueSpot(entry(4, ACROSS)))
    }

    @Test
    fun `it is as wide as its column of print, even between short clues`() {
        // 4 across wasn't read. The clues around it are short, but 8 across fills the column's width.
        val p = puzzle(
            Clue(1, ACROSS, "א", areas = listOf(Area(0.85f, 0.10f, 1f, 0.12f))),
            Clue(7, ACROSS, "ג", areas = listOf(Area(0.80f, 0.16f, 1f, 0.18f))),
            Clue(8, ACROSS, "ד", areas = listOf(Area(0.60f, 0.19f, 1f, 0.21f))),
            Clue(6, DOWN, "ו", areas = listOf(Area(0.10f, 0.80f, 0.40f, 0.82f))), // another column
        )
        assertEquals(ClueSpot(listOf(Area(0.60f, 0.10f, 1f, 0.18f)), approximate = true), p.clueSpot(entry(4, ACROSS)))
    }

    @Test
    fun `between columns it is at the foot of one or the head of the next`() {
        // Down clues in print order: ... 6, 10, 12. 6 ends the middle column, 12 starts the left one.
        val six = Area(0.35f, 0.80f, 0.65f, 0.82f)
        val twelve = Area(0f, 0.50f, 0.3f, 0.52f)
        val p = puzzle(Clue(6, DOWN, "ו", areas = listOf(six)), Clue(12, DOWN, "יב", areas = listOf(twelve)))
        val spot = p.clueSpot(entry(10, DOWN))!!
        assertEquals(true, spot.approximate)
        assertEquals(2, spot.areas.size)
        assertEquals(six.top, spot.areas[0].top)
        assertEquals(true, spot.areas[0].bottom > six.bottom)
        assertEquals(twelve.bottom, spot.areas[1].bottom)
        assertEquals(true, spot.areas[1].top < twelve.top)
    }

    @Test
    fun `nothing located (e g read by Claude), nothing to show`() {
        val p = puzzle(Clue(1, ACROSS, "עיר", "(5)"))
        assertNull(p.clueSpot(entry(1, ACROSS)))
        assertNull(p.clueSpot(entry(4, ACROSS)))
    }
}

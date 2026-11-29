package dev.decryptic.model

import dev.decryptic.Samples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GridTest {

    @Test
    fun `numbers a Hebrew grid right to left like the printed puzzle`() {
        val grid = Samples.hebrewGrid
        assertEquals(
            listOf(1 to 5, 4 to 5, 7 to 5, 8 to 5, 9 to 7, 11 to 2, 14 to 2, 15 to 7, 18 to 5, 19 to 5, 20 to 5, 21 to 5),
            grid.across.map { it.number to it.length },
        )
        assertEquals(
            listOf(1 to 4, 2 to 6, 3 to 3, 4 to 7, 5 to 4, 6 to 6, 10 to 7, 12 to 6, 13 to 6, 16 to 4, 17 to 4, 19 to 3),
            grid.down.map { it.number to it.length },
        )
    }

    @Test
    fun `number 1 is in the top right corner and across entries run leftwards`() {
        val grid = Samples.hebrewGrid
        assertEquals(1, grid.numberAt(Cell(0, 10)))
        assertEquals(6, grid.numberAt(Cell(0, 0)))
        val oneAcross = grid.entry(EntryKey(1, Direction.ACROSS))!!
        assertEquals((10 downTo 6).map { Cell(0, it) }, oneAcross.cells)
        val nineAcross = grid.entry(EntryKey(9, Direction.ACROSS))!!
        assertEquals(Cell(4, 9), nineAcross.cells.first())
        assertEquals(Cell(4, 3), nineAcross.cells.last())
    }

    @Test
    fun `left to right grids number from the top left`() {
        val grid = Grid.fromPattern(listOf("...", ".#.", "..."), rightToLeft = false)
        assertEquals(1, grid.numberAt(Cell(0, 0)))
        assertEquals(2, grid.numberAt(Cell(0, 2)))
        assertEquals(3, grid.numberAt(Cell(2, 0)))
        assertEquals(listOf(Cell(0, 0), Cell(0, 1), Cell(0, 2)), grid.entry(EntryKey(1, Direction.ACROSS))!!.cells)
    }

    @Test
    fun `single unchecked cells belong to no entry in that direction`() {
        val grid = Samples.hebrewGrid
        // Row 1 alternates white and black: the white cells there only belong to down entries.
        assertNull(grid.entryAt(Cell(1, 10), Direction.ACROSS))
        assertEquals(1, grid.entryAt(Cell(1, 10), Direction.DOWN)!!.number)
    }
}

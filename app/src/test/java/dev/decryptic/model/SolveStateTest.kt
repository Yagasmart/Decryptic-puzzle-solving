package dev.decryptic.model

import dev.decryptic.Samples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SolveStateTest {
    private val grid = Samples.hebrewGrid
    private fun fresh() = SolveState(grid, List(grid.rows * grid.cols) { "" })
    private fun SolveState.fill(key: EntryKey, letter: String = "א"): SolveState {
        val e = grid.entry(key)!!
        val l = letters.toMutableList()
        e.cells.forEach { l[grid.index(it)] = letter }
        return copy(letters = l)
    }

    // Cell (0,10) is the first letter of 1 across and of 1 down.
    private val corner = Cell(0, 10)

    @Test
    fun `tap on a crossing cell picks across when both entries are open`() {
        val s = fresh().tap(corner, 1_000)
        assertEquals(Selection(corner, Direction.ACROSS), s.selection)
        assertEquals(EntryKey(1, Direction.ACROSS), s.selectedEntry!!.key)
    }

    @Test
    fun `tap picks the unsolved entry when across is already solved`() {
        val s = fresh().fill(EntryKey(1, Direction.ACROSS)).tap(corner, 1_000)
        assertEquals(Direction.DOWN, s.selection!!.direction)
    }

    @Test
    fun `tap picks across again when both entries are solved`() {
        val s = fresh().fill(EntryKey(1, Direction.ACROSS)).fill(EntryKey(1, Direction.DOWN)).tap(corner, 1_000)
        assertEquals(Direction.ACROSS, s.selection!!.direction)
    }

    @Test
    fun `tap on a cell with one entry selects that entry`() {
        val s = fresh().tap(Cell(1, 10), 1_000)
        assertEquals(Selection(Cell(1, 10), Direction.DOWN), s.selection)
    }

    @Test
    fun `double tap switches to the other entry of the cell`() {
        val s = fresh().tap(corner, 1_000).tap(corner, 1_200)
        assertEquals(Direction.DOWN, s.selection!!.direction)
        // A third quick tap is a new single tap, not another switch.
        assertEquals(Direction.DOWN, s.tap(corner, 1_300).selection!!.direction)
    }

    @Test
    fun `two slow taps are two single taps`() {
        val s = fresh().tap(corner, 1_000).tap(corner, 3_000)
        assertEquals(Direction.ACROSS, s.selection!!.direction)
    }

    @Test
    fun `double tap on a cell with one entry keeps it`() {
        val s = fresh().tap(Cell(1, 10), 1_000).tap(Cell(1, 10), 1_100)
        assertEquals(Selection(Cell(1, 10), Direction.DOWN), s.selection)
    }

    @Test
    fun `tapping inside the selected entry moves the cursor without switching`() {
        val down = fresh().tap(corner, 1_000).tap(corner, 1_100)
        val moved = down.tap(Cell(2, 10), 5_000) // also part of 7 across, but 1 down is selected
        assertEquals(Selection(Cell(2, 10), Direction.DOWN), moved.selection)
    }

    @Test
    fun `typing fills the entry in reading order`() {
        var s = fresh().tap(corner, 0)
        for (ch in listOf("ש", "ל", "ו", "מ", "ה")) s = s.input(ch)
        val entry = grid.entry(EntryKey(1, Direction.ACROSS))!!
        assertEquals(listOf("ש", "ל", "ו", "מ", "ה"), entry.cells.map { s.letterAt(it) })
        assertEquals(entry.cells.last(), s.selection!!.cell)
    }

    @Test
    fun `final letters are written in their regular form`() {
        var s = fresh().tap(corner, 0)
        for (ch in listOf("ך", "ם", "ן", "ף", "ץ")) s = s.input(ch)
        val entry = grid.entry(EntryKey(1, Direction.ACROSS))!!
        assertEquals(listOf("כ", "מ", "נ", "פ", "צ"), entry.cells.map { s.letterAt(it) })
    }

    @Test
    fun `normalize leaves other letters alone`() {
        assertEquals("ש", Letters.normalize("ש"))
        assertEquals("A", Letters.normalize("A"))
        assertEquals("", Letters.normalize(""))
        assertEquals("מנ", Letters.normalize("םן"))
    }

    @Test
    fun `backspace clears then steps back`() {
        var s = fresh().tap(corner, 0).input("א").input("ב")
        s = s.backspace() // cursor is on the empty 3rd cell: clears the 2nd and moves there
        assertEquals("", s.letterAt(Cell(0, 9)))
        assertEquals(Cell(0, 9), s.selection!!.cell)
        s = s.backspace()
        assertEquals("", s.letterAt(Cell(0, 10)))
        assertEquals(Cell(0, 10), s.selection!!.cell)
    }

    @Test
    fun `arrow keys jump over blocks and report the edge`() {
        val s = fresh().tap(Cell(0, 6), 0) // left of the block at (0,5)
        val moved = s.move(0, -1)!!
        assertEquals(Cell(0, 4), moved.selection!!.cell)
        assertNull(fresh().tap(corner, 0).move(0, 1))
        assertNull(fresh().tap(corner, 0).move(-1, 0))
    }

    @Test
    fun `selecting from the clue list goes to the first empty cell`() {
        val entry = grid.entry(EntryKey(4, Direction.DOWN))!!
        val s = fresh().tap(entry.cells[0], 0).input("א").input("ב").selectEntry(entry)
        // 4 down starts at (0,4) which is also 4 across; the tap picked across, so only (0,4) and (0,3) were typed.
        assertEquals(Selection(entry.cells[1], Direction.DOWN), s.selection)
    }

    @Test
    fun `complete once every white cell has a letter`() {
        val whites = (0 until grid.rows * grid.cols).filter { !grid.isBlock(it / grid.cols, it % grid.cols) }
        val allButOne = List(grid.rows * grid.cols) { i -> if (i in whites.drop(1)) "א" else "" }
        assertEquals(false, fresh().isComplete())
        assertEquals(false, SolveState(grid, allButOne).isComplete())
        assertEquals(true, SolveState(grid, allButOne.toMutableList().also { it[whites.first()] = "ב" }).isComplete())
    }
}

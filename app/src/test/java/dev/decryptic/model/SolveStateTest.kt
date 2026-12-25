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
    }

    @Test
    fun `after the last letter the cursor goes to the next entry in the same direction`() {
        var s = fresh().tap(corner, 0)
        repeat(5) { s = s.input("א") }
        // 1 across → 4 across, on its first cell.
        assertEquals(EntryKey(4, Direction.ACROSS), s.selectedEntry!!.key)
        assertEquals(grid.entry(EntryKey(4, Direction.ACROSS))!!.cells.first(), s.selection!!.cell)

        // 1 down → 2 down, not the next across entry.
        var d = fresh().tap(corner, 0).switchDirection()
        repeat(4) { d = d.input("א") }
        assertEquals(EntryKey(2, Direction.DOWN), d.selectedEntry!!.key)
    }

    @Test
    fun `the next entry opens on its first empty cell`() {
        // (0,4) starts 4 across and 4 down: filling 4 down leaves 4 across with its first letter.
        var s = fresh().selectEntry(grid.entry(EntryKey(4, Direction.DOWN))!!)
        repeat(7) { s = s.input("א") }
        s = s.selectEntry(grid.entry(EntryKey(1, Direction.ACROSS))!!)
        repeat(5) { s = s.input("ב") }
        assertEquals(Selection(grid.entry(EntryKey(4, Direction.ACROSS))!!.cells[1], Direction.ACROSS), s.selection)
    }

    @Test
    fun `after the last entry of a direction the cursor goes on in clue order, round again`() {
        // The last across clue leads to the first down one; the last down clue back to the first across.
        var s = fresh().selectEntry(grid.across.last())
        repeat(grid.across.last().length) { s = s.input("א") }
        assertEquals(grid.down.first().key, s.selectedEntry!!.key)
        var d = fresh().selectEntry(grid.down.last())
        repeat(grid.down.last().length) { d = d.input("א") }
        assertEquals(grid.across.first().key, d.selectedEntry!!.key)
    }

    @Test
    fun `typing skips cells that are already filled`() {
        val entry = grid.entry(EntryKey(1, Direction.ACROSS))!!
        val s = fresh().withLetters(entry.cells[1], entry.cells[2]).tap(corner, 0).input("ב")
        assertEquals(Selection(entry.cells[3], Direction.ACROSS), s.selection)
    }

    @Test
    fun `with nothing empty after the cursor, typing goes back to an empty cell of the entry`() {
        val entry = grid.entry(EntryKey(1, Direction.ACROSS))!!
        val s = fresh().withLetters(entry.cells[1], entry.cells[2], entry.cells[3])
            .copy(selection = Selection(entry.cells[4], Direction.ACROSS))
            .input("ב")
        assertEquals(Selection(entry.cells[0], Direction.ACROSS), s.selection)
    }

    @Test
    fun `a filled entry leads to the next entry that still has an empty cell`() {
        // 1 across is one letter short, and 4 across is already filled: the cursor skips to 7 across.
        val entry = grid.entry(EntryKey(1, Direction.ACROSS))!!
        val s = fresh().withLetters(*entry.cells.drop(1).toTypedArray()).fill(EntryKey(4, Direction.ACROSS))
            .tap(corner, 0)
            .input("ב")
        assertEquals(EntryKey(7, Direction.ACROSS), s.selectedEntry!!.key)
        // Retyping a letter of a filled entry moves on the same way.
        val again = s.copy(selection = Selection(entry.cells[2], Direction.ACROSS)).input("ג")
        assertEquals(EntryKey(7, Direction.ACROSS), again.selectedEntry!!.key)
    }

    @Test
    fun `when the whole grid is filled the cursor stays`() {
        val all = (0 until grid.rows * grid.cols).filter { !grid.isBlock(it / grid.cols, it % grid.cols) }
        val s = fresh().withLetters(*all.drop(1).map { Cell(it / grid.cols, it % grid.cols) }.toTypedArray())
        val first = Cell(all.first() / grid.cols, all.first() % grid.cols)
        val typed = s.select(first).input("ב")
        assertEquals(first, typed.selection!!.cell)
        assertEquals(true, typed.isComplete())
    }

    @Test
    fun `a letter finishes the entry when it leaves no empty cell in it`() {
        val entry = grid.entry(EntryKey(1, Direction.ACROSS))!!
        var s = fresh().tap(corner, 0)
        repeat(4) {
            assertEquals(false, s.inputFinishesEntry())
            s = s.input("א")
        }
        assertEquals(true, s.inputFinishesEntry()) // the last empty cell, at the end

        // The only gap is in the middle: filling it solves the entry.
        val gap = s.input("א").backspaceAt(entry.cells[2])
        assertEquals(true, gap.inputFinishesEntry())
        // On the last cell with a gap before it, typing goes back to the gap instead.
        assertEquals(false, gap.copy(selection = Selection(entry.cells[4], Direction.ACROSS)).inputFinishesEntry())
        // Retyping a letter of a filled entry moves on too.
        val solved = s.input("א").copy(selection = Selection(entry.cells[2], Direction.ACROSS))
        assertEquals(true, solved.inputFinishesEntry())
        assertEquals(false, fresh().inputFinishesEntry())
    }

    private fun SolveState.withLetters(vararg cells: Cell, letter: String = "א"): SolveState {
        val l = letters.toMutableList()
        cells.forEach { l[grid.index(it)] = letter }
        return copy(letters = l)
    }

    private fun SolveState.backspaceAt(cell: Cell): SolveState =
        copy(selection = Selection(cell, Direction.ACROSS)).backspace()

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

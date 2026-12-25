package dev.decryptic.model

/** The cursor: a cell and the direction of the entry being solved through it. */
data class Selection(val cell: Cell, val direction: Direction)

/**
 * Everything the solve screen needs, as an immutable value. All rules for choosing, switching and
 * filling entries live here so they can be tested without a device.
 */
data class SolveState(
    val grid: Grid,
    val letters: List<String>,
    val selection: Selection? = null,
    /** The last tap, used to recognise a double tap on the same cell. */
    val lastTap: Tap? = null,
) {
    data class Tap(val cell: Cell, val timeMillis: Long)

    val selectedEntry: Entry? get() = selection?.let { grid.entryAt(it.cell, it.direction) }

    fun letterAt(cell: Cell): String = letters.getOrElse(grid.index(cell)) { "" }

    fun isSolved(entry: Entry): Boolean = entry.cells.all { letterAt(it).isNotEmpty() }

    /** Every white cell has a letter (the answers themselves aren't known, so this is "solved"). */
    fun isComplete(): Boolean = (0 until grid.rows).all { r ->
        (0 until grid.cols).all { c -> grid.isBlock(r, c) || letters.getOrElse(r * grid.cols + c) { "" }.isNotEmpty() }
    }

    /**
     * The direction a plain tap on [cell] selects. When the cell belongs to both an across and a down
     * entry: the one that is not solved yet, and the across (horizontal) one when both or neither are.
     */
    fun preferredDirection(cell: Cell): Direction? {
        val across = grid.entryAt(cell, Direction.ACROSS)
        val down = grid.entryAt(cell, Direction.DOWN)
        return when {
            across == null && down == null -> null
            across == null -> Direction.DOWN
            down == null -> Direction.ACROSS
            isSolved(across) && !isSolved(down) -> Direction.DOWN
            else -> Direction.ACROSS
        }
    }

    /**
     * A tap on [cell]. A second tap on the same cell within [doubleTapMillis] is a double tap and
     * switches to the cell's other entry. A single tap picks the entry by [preferredDirection], except
     * that tapping a cell of the entry already selected only moves the cursor inside it.
     */
    fun tap(cell: Cell, timeMillis: Long, doubleTapMillis: Long = DOUBLE_TAP_MILLIS): SolveState {
        if (!grid.isWhite(cell)) return this
        val previous = lastTap
        val isDouble = previous != null && previous.cell == cell &&
            timeMillis - previous.timeMillis in 0..doubleTapMillis
        if (isDouble) return switchDirection(cell).copy(lastTap = null)
        return select(cell).copy(lastTap = Tap(cell, timeMillis))
    }

    /** Single-tap rule, without double-tap bookkeeping. */
    fun select(cell: Cell): SolveState {
        if (!grid.isWhite(cell)) return this
        val current = selectedEntry
        if (current != null && cell in current.cells) {
            return copy(selection = Selection(cell, current.direction))
        }
        val direction = preferredDirection(cell) ?: return copy(selection = Selection(cell, Direction.ACROSS))
        return copy(selection = Selection(cell, direction))
    }

    /** Double-tap rule: switch [cell] to its other entry, if it has one. */
    fun switchDirection(at: Cell? = selection?.cell): SolveState {
        val cell = at ?: return this
        if (!grid.isWhite(cell)) return this
        val sel = selection
        val currentDirection = if (sel != null && sel.cell == cell) sel.direction else preferredDirection(cell)
        val target = currentDirection?.other ?: return select(cell)
        return if (grid.entryAt(cell, target) != null) {
            copy(selection = Selection(cell, target))
        } else {
            copy(selection = Selection(cell, currentDirection))
        }
    }

    /** Select an entry from the clue list: the cursor goes to its first empty cell (or its first cell). */
    fun selectEntry(entry: Entry): SolveState {
        val cell = entry.cells.firstOrNull { letterAt(it).isEmpty() } ?: entry.cells.first()
        return copy(selection = Selection(cell, entry.direction), lastTap = null)
    }

    /**
     * Type a letter (final Hebrew forms become regular) into the selected cell, then move on to the next
     * empty cell of the entry, skipping filled ones (wrapping round to an empty cell before this one if
     * there's none after it). Once the entry has no empty cell left, the cursor goes on to the next
     * entry that still has one ([nextOpenEntry]), on its first empty cell. When the whole grid is filled,
     * it stays where it is.
     */
    fun input(letter: String): SolveState {
        val sel = selection ?: return this
        val updated = letters.toMutableList().also { it[grid.index(sel.cell)] = Letters.normalize(letter) }
        val typed = copy(letters = updated, lastTap = null)
        val entry = grid.entryAt(sel.cell, sel.direction) ?: return typed
        val i = entry.cells.indexOf(sel.cell)
        val empty = (entry.cells.drop(i + 1) + entry.cells.take(i)).firstOrNull { typed.letterAt(it).isEmpty() }
        if (empty != null) return typed.copy(selection = sel.copy(cell = empty))
        val next = typed.nextOpenEntry(entry) ?: return typed
        return typed.selectEntry(next)
    }

    /**
     * The entry after [entry] in clue order (all across clues, then all down clues, round again) that
     * still has an empty cell; null when every other entry is filled.
     */
    fun nextOpenEntry(entry: Entry): Entry? {
        val list = grid.across + grid.down
        val i = list.indexOfFirst { it.key == entry.key }
        if (i < 0) return null
        return (1 until list.size).asSequence()
            .map { list[(i + it) % list.size] }
            .firstOrNull { e -> e.cells.any { letterAt(it).isEmpty() } }
    }

    /**
     * Whether the next letter typed finishes the selected entry: it leaves no empty cell in it, so the
     * cursor moves on to another entry. A TV remote then leaves typing and goes back to moving around the
     * grid.
     */
    fun inputFinishesEntry(): Boolean {
        val sel = selection ?: return false
        val entry = grid.entryAt(sel.cell, sel.direction) ?: return false
        return entry.cells.all { it == sel.cell || letterAt(it).isNotEmpty() }
    }

    /** Clear the selected cell, or step back and clear the previous cell when this one is already empty. */
    fun backspace(): SolveState {
        val sel = selection ?: return this
        val updated = letters.toMutableList()
        if (updated[grid.index(sel.cell)].isNotEmpty()) {
            updated[grid.index(sel.cell)] = ""
            return copy(letters = updated, lastTap = null)
        }
        val entry = grid.entryAt(sel.cell, sel.direction) ?: return this
        val previous = entry.cells.getOrNull(entry.cells.indexOf(sel.cell) - 1) ?: return this
        updated[grid.index(previous)] = ""
        return copy(letters = updated, selection = sel.copy(cell = previous), lastTap = null)
    }

    /** Clear every letter of the selected entry. */
    fun clearEntry(): SolveState {
        val entry = selectedEntry ?: return this
        val updated = letters.toMutableList()
        for (cell in entry.cells) updated[grid.index(cell)] = ""
        return copy(letters = updated, selection = selection?.copy(cell = entry.cells.first()), lastTap = null)
    }

    /**
     * Move the cursor one white cell in a visual direction (arrow keys / D-pad), jumping over blocks.
     * Returns null when there is no white cell that way, so the caller can let focus leave the grid.
     */
    fun move(dRow: Int, dCol: Int): SolveState? {
        val sel = selection ?: return firstCellState()
        var r = sel.cell.row + dRow
        var c = sel.cell.col + dCol
        while (grid.inBounds(r, c) && grid.isBlock(r, c)) { r += dRow; c += dCol }
        if (!grid.inBounds(r, c)) return null
        val cell = Cell(r, c)
        val keep = if (dRow != 0) Direction.DOWN else Direction.ACROSS
        val direction = when {
            grid.entryAt(cell, sel.direction) != null -> sel.direction
            grid.entryAt(cell, keep) != null -> keep
            else -> preferredDirection(cell) ?: sel.direction
        }
        return copy(selection = Selection(cell, direction), lastTap = null)
    }

    /** Selects the first entry when nothing is selected yet. */
    fun firstCellState(): SolveState {
        val first = grid.entries.firstOrNull() ?: return this
        return selectEntry(first)
    }

    /** Next (or previous) entry in clue order: all across clues, then all down clues. */
    fun nextEntry(forward: Boolean = true): SolveState {
        val list = grid.across + grid.down
        if (list.isEmpty()) return this
        val current = selectedEntry
        val i = if (current == null) -1 else list.indexOfFirst { it.key == current.key }
        val next = if (forward) list[(i + 1).mod(list.size)] else list[(i - 1).mod(list.size)]
        return selectEntry(next)
    }

    companion object {
        const val DOUBLE_TAP_MILLIS = 350L
    }
}

package dev.decryptic.model

import kotlinx.serialization.Serializable

@Serializable
enum class Direction {
    ACROSS, DOWN;

    val other: Direction get() = if (this == ACROSS) DOWN else ACROSS
}

/** A cell position in visual coordinates: column 0 is the leftmost column, whatever the reading direction. */
@Serializable
data class Cell(val row: Int, val col: Int)

@Serializable
data class Clue(
    val number: Int,
    val direction: Direction,
    val text: String,
    /** Length marks as printed, e.g. "(5)" or "(4,3) (מ)". */
    val enumeration: String = "",
    /**
     * Where the clue is printed in the puzzle's picture: one box per column it runs over (usually one).
     * Known when the clue was read on the device; empty otherwise.
     */
    val areas: List<Area> = emptyList(),
)

/** A couple of printed lines, as a fraction of the page height. */
private const val NEARBY = 0.04f

/** A box in a picture, as fractions (0..1) of the picture's width and height. */
@Serializable
data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun union(o: Area) = Area(minOf(left, o.left), minOf(top, o.top), maxOf(right, o.right), maxOf(bottom, o.bottom))

    /** In the same column of print: they overlap across at least half the narrower one's width. */
    fun sameColumn(o: Area): Boolean = minOf(right, o.right) - maxOf(left, o.left) >= 0.5f * minOf(width, o.width)

    fun clamped() = Area(left.coerceIn(0f, 1f), top.coerceIn(0f, 1f), right.coerceIn(0f, 1f), bottom.coerceIn(0f, 1f))
}

/**
 * Where a clue is printed. [approximate] when the clue itself wasn't located (it wasn't read) and [areas]
 * is the stretch of print between the located clues around it.
 */
data class ClueSpot(val areas: List<Area>, val approximate: Boolean)

/** One answer slot in the grid. [cells] are in reading order (first letter first). */
data class Entry(val number: Int, val direction: Direction, val cells: List<Cell>) {
    val length: Int get() = cells.size
    val key: EntryKey get() = EntryKey(number, direction)
}

data class EntryKey(val number: Int, val direction: Direction)

/**
 * The shape of a crossword: which cells are blocks, and the numbered entries that follow from it.
 * Numbering is the standard one: reading row by row (right to left for Hebrew puzzles), every white
 * cell that starts an across or down entry of two or more letters gets the next number.
 */
class Grid(val rows: Int, val cols: Int, blocks: List<Boolean>, val rightToLeft: Boolean) {
    private val block = BooleanArray(rows * cols) { blocks.getOrElse(it) { false } }

    init {
        require(rows > 0 && cols > 0) { "Grid must have at least one row and column" }
    }

    fun index(cell: Cell) = cell.row * cols + cell.col
    fun inBounds(row: Int, col: Int) = row in 0 until rows && col in 0 until cols
    fun isBlock(row: Int, col: Int) = !inBounds(row, col) || block[row * cols + col]
    fun isWhite(row: Int, col: Int) = !isBlock(row, col)
    fun isWhite(cell: Cell) = isWhite(cell.row, cell.col)

    /** Column step that moves one letter forward in an across entry. */
    val acrossStep: Int get() = if (rightToLeft) -1 else 1

    /** Columns of one row in reading order. */
    val readingColumns: IntProgression get() = if (rightToLeft) (cols - 1 downTo 0) else (0 until cols)

    val numbers: IntArray
    val entries: List<Entry>
    private val acrossAt = arrayOfNulls<Entry>(rows * cols)
    private val downAt = arrayOfNulls<Entry>(rows * cols)

    init {
        val nums = IntArray(rows * cols)
        val list = mutableListOf<Entry>()
        var next = 1
        for (r in 0 until rows) {
            for (c in readingColumns) {
                if (isBlock(r, c)) continue
                val startsAcross = isBlock(r, c - acrossStep) && isWhite(r, c + acrossStep)
                val startsDown = isBlock(r - 1, c) && isWhite(r + 1, c)
                if (!startsAcross && !startsDown) continue
                val number = next++
                nums[r * cols + c] = number
                if (startsAcross) {
                    val cells = mutableListOf<Cell>()
                    var cc = c
                    while (isWhite(r, cc)) { cells += Cell(r, cc); cc += acrossStep }
                    list += Entry(number, Direction.ACROSS, cells)
                }
                if (startsDown) {
                    val cells = mutableListOf<Cell>()
                    var rr = r
                    while (isWhite(rr, c)) { cells += Cell(rr, c); rr++ }
                    list += Entry(number, Direction.DOWN, cells)
                }
            }
        }
        numbers = nums
        entries = list
        for (e in list) {
            val target = if (e.direction == Direction.ACROSS) acrossAt else downAt
            for (cell in e.cells) target[index(cell)] = e
        }
    }

    fun numberAt(cell: Cell): Int = if (inBounds(cell.row, cell.col)) numbers[index(cell)] else 0

    fun entryAt(cell: Cell, direction: Direction): Entry? {
        if (!inBounds(cell.row, cell.col)) return null
        return if (direction == Direction.ACROSS) acrossAt[index(cell)] else downAt[index(cell)]
    }

    fun entry(key: EntryKey): Entry? = entries.firstOrNull { it.number == key.number && it.direction == key.direction }

    val across: List<Entry> get() = entries.filter { it.direction == Direction.ACROSS }
    val down: List<Entry> get() = entries.filter { it.direction == Direction.DOWN }

    /** One text line per row, '#' for blocks and '.' for white cells; handy in tests and logs. */
    fun pattern(): List<String> = (0 until rows).map { r ->
        (0 until cols).joinToString("") { c -> if (isBlock(r, c)) "#" else "." }
    }

    companion object {
        fun fromPattern(lines: List<String>, rightToLeft: Boolean): Grid {
            val rows = lines.size
            val cols = lines.maxOf { it.length }
            val blocks = lines.flatMap { line -> (0 until cols).map { c -> line.getOrElse(c) { '#' } == '#' } }
            return Grid(rows, cols, blocks, rightToLeft)
        }
    }
}

@Serializable
data class Puzzle(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
    val rows: Int,
    val cols: Int,
    /** Row-major, visual columns (column 0 is the leftmost). */
    val blocks: List<Boolean>,
    val rightToLeft: Boolean = true,
    val clues: List<Clue> = emptyList(),
    /** Row-major letters typed by the user; "" for an empty cell. */
    val letters: List<String> = List(rows * cols) { "" },
    /** File name (inside the puzzles folder) of the image the puzzle came from, if kept. */
    val imageFile: String? = null,
    /**
     * Picture of the title printed above the grid. Shown as the puzzle's name while [title] is blank,
     * i.e. when the title couldn't be read as text and the user didn't type one.
     */
    val titleImageFile: String? = null,
) {
    val grid: Grid by lazy { Grid(rows, cols, blocks, rightToLeft) }

    fun clueFor(entry: Entry): Clue? =
        clues.firstOrNull { it.number == entry.number && it.direction == entry.direction }

    /**
     * Where the clue of [entry] is printed in the picture. A clue that wasn't located lies between the
     * located clues before and after it in print order (across clues, then down), so that stretch is
     * given instead. Null when no clue was located (e.g. clues read by Claude, or typed).
     */
    fun clueSpot(entry: Entry): ClueSpot? {
        clueFor(entry)?.areas?.takeIf { it.isNotEmpty() }?.let { return ClueSpot(it, approximate = false) }
        val order = grid.across + grid.down
        val i = order.indexOfFirst { it.key == entry.key }
        if (i < 0) return null
        val before = order.subList(0, i).asReversed().firstNotNullOfOrNull { clueFor(it)?.areas?.lastOrNull() }
        val after = order.subList(i + 1, order.size).firstNotNullOfOrNull { clueFor(it)?.areas?.firstOrNull() }
        val areas = if (before != null && after != null && before.sameColumn(after) && after.top >= before.top) {
            listOf(before.union(after))
        } else {
            // Different columns (or one neighbour only): it's just below the clue before, or just above the one after.
            listOfNotNull(
                before?.let { it.copy(bottom = it.bottom + NEARBY) },
                after?.let { it.copy(top = it.top - NEARBY) },
            )
        }
        // As wide as the whole column of print: the clue may be longer than the ones around it.
        val located = clues.flatMap { it.areas }
        val wide = areas.map { a ->
            val column = located.filter { it.sameColumn(a) }
            a.copy(left = column.minOf { it.left }, right = column.maxOf { it.right }).clamped()
        }
        return wide.takeIf { it.isNotEmpty() }?.let { ClueSpot(it, approximate = true) }
    }

    /** Fraction of white cells that have a letter, 0..1. */
    fun progress(): Float {
        var white = 0
        var filled = 0
        for (i in 0 until rows * cols) {
            if (blocks.getOrElse(i) { false }) continue
            white++
            if (letters.getOrElse(i) { "" }.isNotEmpty()) filled++
        }
        return if (white == 0) 0f else filled.toFloat() / white
    }
}

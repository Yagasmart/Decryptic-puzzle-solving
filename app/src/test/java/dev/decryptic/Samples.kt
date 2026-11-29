package dev.decryptic

import dev.decryptic.model.Clue
import dev.decryptic.model.Direction
import dev.decryptic.model.Grid
import dev.decryptic.model.Puzzle

/** Test fixtures. */
object Samples {
    /**
     * The 11×11 grid of a Hebrew "תרתי משמע" puzzle, as it looks on the page (left to right).
     * Numbered right to left it gives across 1 4 7 8 9 11 14 15 18 19 20 21 and down 1 2 3 4 5 6 10 12 13 16 17 19.
     */
    val hebrewPattern = listOf(
        ".....#.....",
        ".#.#.#.#.#.",
        ".....#.....",
        ".#.#.###.#.",
        "..#.......#",
        ".#.#.#.#.#.",
        "#.......#..",
        ".#.###.#.#.",
        ".....#.....",
        ".#.#.#.#.#.",
        ".....#.....",
    )

    val hebrewGrid: Grid get() = Grid.fromPattern(hebrewPattern, rightToLeft = true)

    /** Made-up clues (not from any newspaper) for the sample grid, numbered like the real puzzle. */
    val hebrewClues: List<Clue> = listOf(
        Clue(1, Direction.ACROSS, "עיר הבירה של צרפת, בקיצור", "(5)"),
        Clue(4, Direction.ACROSS, "שמש של בוקר", "(5)"),
        Clue(7, Direction.ACROSS, "ספר עם הרבה דפים", "(5)"),
        Clue(8, Direction.ACROSS, "ציפור קטנה ושרה", "(5)"),
        Clue(9, Direction.ACROSS, "מכונה שעושה הכל לבד", "(7)"),
        Clue(11, Direction.ACROSS, "כן באנגלית", "(2)"),
        Clue(14, Direction.ACROSS, "רוח צד", "(2)"),
        Clue(15, Direction.ACROSS, "מקום שבו גרים הרבה אנשים", "(4,3)"),
        Clue(18, Direction.ACROSS, "פרי צהוב וחמוץ", "(5)"),
        Clue(19, Direction.ACROSS, "צבע של שמיים", "(5)"),
        Clue(20, Direction.ACROSS, "מה ששומעים בקונצרט", "(5)"),
        Clue(21, Direction.ACROSS, "יש לו ארבע רגליים ואין לו ידיים", "(5)"),
        Clue(1, Direction.DOWN, "חסר לב", "(4)"),
        Clue(2, Direction.DOWN, "ינהגו איפה ואיפה", "(2,4)"),
        Clue(3, Direction.DOWN, "שער ישן", "(3)"),
        Clue(4, Direction.DOWN, "אחד מחמישה, מלמטה", "(7)"),
        Clue(5, Direction.DOWN, "כאן צריך להיות", "(4)"),
        Clue(6, Direction.DOWN, "מעט גשם ממרחק קצר", "(6,6)"),
        Clue(10, Direction.DOWN, "נתנו תמיכה", "(2,5)"),
        Clue(12, Direction.DOWN, "ראו 6 מאונך", "(6)"),
        Clue(13, Direction.DOWN, "מודה על גשר", "(4,2)"),
        Clue(16, Direction.DOWN, "חולות החוף", "(4)"),
        Clue(17, Direction.DOWN, "גזירת שיער", "(4)"),
        Clue(19, Direction.DOWN, "לא, אין ריקוד", "(3)"),
    )

    fun hebrewPuzzle(letters: List<String>? = null): Puzzle {
        val grid = hebrewGrid
        val blocks = (0 until grid.rows * grid.cols).map { grid.isBlock(it / grid.cols, it % grid.cols) }
        return Puzzle(
            id = "sample",
            title = "תרתי משמע",
            createdAt = 1_780_000_000_000,
            rows = grid.rows,
            cols = grid.cols,
            blocks = blocks,
            rightToLeft = true,
            clues = hebrewClues,
            letters = letters ?: List(grid.rows * grid.cols) { "" },
        )
    }
}

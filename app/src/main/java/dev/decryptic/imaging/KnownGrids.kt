package dev.decryptic.imaging

/**
 * Grids that are printed the same every time. "תרתי משמע" (7 Days) uses one fixed 11×11 grid each week,
 * with the same numbering, so a detected grid only needs a light check against it: when it's close (a few
 * cells misread at most), the known grid is used exactly and the manual grid check can be skipped.
 */
object KnownGrids {
    /** Rows as they look on the page (left to right); '#' is a block. */
    val TARTEI_MASHMA: List<String> = listOf(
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

    private val all = listOf(TARTEI_MASHMA)

    /** Up to this many cells may differ from a known grid and still count as that grid. */
    const val TOLERANCE = 4

    /** The known grid's blocks (row-major) if [d] is a known grid, else null. */
    fun match(d: GridDetection): List<Boolean>? {
        for (pattern in all) {
            if (pattern.size != d.rows || pattern[0].length != d.cols) continue
            val blocks = pattern.flatMap { row -> row.map { it == '#' } }
            val differences = blocks.indices.count { blocks[it] != d.blocks[it] }
            if (differences <= TOLERANCE) return blocks
        }
        return null
    }
}

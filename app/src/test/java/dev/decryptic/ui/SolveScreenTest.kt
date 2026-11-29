package dev.decryptic.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import dev.decryptic.Samples
import dev.decryptic.model.Cell
import dev.decryptic.model.Direction
import dev.decryptic.model.EntryKey
import dev.decryptic.model.Puzzle
import dev.decryptic.model.SolveState
import dev.decryptic.ui.theme.DecrypticTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Holds a puzzle and its solve state the way the view model does, with a controllable clock. */
private class Harness(puzzle: Puzzle) {
    var puzzle by mutableStateOf(puzzle)
    var state by mutableStateOf(SolveState(puzzle.grid, puzzle.letters).firstCellState())
    var now = 10_000L

    val actions = SolveActions(
        onBack = {},
        onTap = { cell -> state = state.tap(cell, now) },
        onTapAt = { cell, t -> state = state.tap(cell, t) },
        onSwitch = { state = state.switchDirection() },
        onLetter = { state = state.input(it) },
        onBackspace = { state = state.backspace() },
        onMove = { dr, dc -> state.move(dr, dc)?.let { state = it; true } ?: false },
        onSelectEntry = { state = state.selectEntry(it) },
        onNextEntry = { state = state.nextEntry(it) },
        onEditClue = { _, _, _ -> },
        loadPicture = { null },
        loadTitleImage = { p -> if (p.titleImageFile != null) sampleTitleImage() else null },
    )
}

private val screenshots: String = System.getProperty("decryptic.screenshots") ?: "build/screenshots"

private fun partlySolved(): Puzzle {
    val grid = Samples.hebrewGrid
    var s = SolveState(grid, List(grid.rows * grid.cols) { "" })
    s = s.selectEntry(grid.entry(EntryKey(1, Direction.ACROSS))!!)
    "שלומי".forEach { s = s.input(it.toString()) }
    s = s.selectEntry(grid.entry(EntryKey(4, Direction.DOWN))!!)
    "אבגדהוז".drop(1).forEach { s = s.input(it.toString()) }
    return Samples.hebrewPuzzle(s.letters)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xxhdpi")
class PhoneSolveScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `tap selects across, double tap switches to down`() {
        val h = Harness(partlySolved())
        compose.setContent { DecrypticTheme(isTv = false) { Surface { SolveScreen(h.puzzle, h.state, h.actions) } } }
        val grid = compose.onNodeWithTag("grid")
        val bounds = grid.fetchSemanticsNode().size
        val cellW = bounds.width / 11f
        val cellH = bounds.height / 11f
        fun center(cell: Cell) = Offset((cell.col + 0.5f) * cellW, (cell.row + 0.5f) * cellH)

        // (2,10) is the first cell of 7 across and the third cell of 1 down: both open, so across.
        val cell = Cell(2, 10)
        h.now = 20_000
        grid.performTouchInput { click(center(cell)) }
        compose.waitForIdle()
        assertEquals(EntryKey(7, Direction.ACROSS), h.state.selectedEntry!!.key)

        h.now = 20_150
        grid.performTouchInput { click(center(cell)) }
        compose.waitForIdle()
        assertEquals(EntryKey(1, Direction.DOWN), h.state.selectedEntry!!.key)
        compose.onRoot().captureRoboImage("$screenshots/phone-solve-down.png")

        // (0,6) is in 1 across (solved) and 3 down (open): a tap picks the open one.
        h.now = 30_000
        grid.performTouchInput { click(center(Cell(0, 6))) }
        compose.waitForIdle()
        assertEquals(EntryKey(3, Direction.DOWN), h.state.selectedEntry!!.key)
        compose.onRoot().captureRoboImage("$screenshots/phone-solve.png")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "iw-ldrtl-w960dp-h540dp-land-television-xhdpi")
class TvSolveScreenHebrewTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `tv layout in hebrew`() {
        val h = Harness(partlySolved().copy(title = "", titleImageFile = "sample-title.png"))
        h.state = h.state.selectEntry(h.puzzle.grid.entry(EntryKey(9, Direction.ACROSS))!!)
        compose.setContent { DecrypticTheme(isTv = true) { Surface { SolveScreen(h.puzzle, h.state, h.actions) } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$screenshots/he-tv-solve.png")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-land-television-xhdpi")
class TvSolveScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `tv layout`() {
        // No text title: the header shows the picture of the printed title.
        val h = Harness(partlySolved().copy(title = "", titleImageFile = "sample-title.png"))
        h.state = h.state.selectEntry(h.puzzle.grid.entry(EntryKey(9, Direction.ACROSS))!!)
        compose.setContent { DecrypticTheme(isTv = true) { Surface { SolveScreen(h.puzzle, h.state, h.actions) } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$screenshots/tv-solve.png")
    }
}

package dev.decryptic.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.decryptic.Samples
import dev.decryptic.model.Cell
import dev.decryptic.model.SolveState
import dev.decryptic.ui.theme.DecrypticTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Solving with a TV remote: the keyboard keeps the focus throughout. Viewing, the arrows move the grid's
 * cursor and OK starts typing; typing, the arrows move between the keys and OK presses one; Back returns
 * to viewing.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "iw-ldrtl-w960dp-h540dp-land-television-xhdpi")
class TvNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `viewing moves in the grid, OK starts typing with the arrows on the keyboard, Back returns to viewing`() {
        val puzzle = Samples.hebrewPuzzle()
        var state by mutableStateOf(SolveState(puzzle.grid, puzzle.letters).firstCellState())
        val actions = SolveActions(
            onBack = {},
            onTap = { state = state.tap(it, 0) },
            onTapAt = { cell, t -> state = state.tap(cell, t) },
            onSwitch = { state = state.switchDirection() },
            onLetter = { state = state.input(it) },
            onBackspace = { state = state.backspace() },
            onMove = { dr, dc -> state.move(dr, dc)?.let { state = it; true } ?: false },
            onSelectEntry = { state = state.selectEntry(it) },
            onNextEntry = { state = state.nextEntry(it) },
            onEditClue = { _, _, _ -> },
            loadPicture = { null },
        )
        compose.setContent {
            // A TV has no touch screen: the remote puts the UI in keyboard (non-touch) mode.
            val inputMode = LocalInputModeManager.current
            LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
            DecrypticTheme(isTv = true) { Surface { SolveScreen(puzzle, state, actions) } }
        }
        compose.waitForIdle()
        val keyboard = compose.onNodeWithTag("keyboard")
        fun press(key: Key, times: Int = 1) {
            keyboard.performKeyInput { repeat(times) { pressKey(key) } }
            compose.waitForIdle()
        }
        keyboard.assertIsFocused()
        // Viewing: OK would press the mode key.
        compose.onNodeWithTag("key-mode").assertIsSelected()

        // Viewing: an arrow moves the grid's cursor one cell (left on screen).
        val start = state.selection!!.cell
        press(Key.DirectionLeft)
        val cell = Cell(start.row, start.col - 1)
        assertEquals(cell, state.selection!!.cell)

        // OK: typing, from the first letter. Arrows now move on the keyboard: ק → ר → א, and OK types it.
        press(Key.DirectionCenter)
        compose.onNodeWithContentDescription("ק").assertIsSelected()
        press(Key.DirectionRight, times = 2)
        compose.onNodeWithContentDescription("א").assertIsSelected()
        assertEquals(cell, state.selection!!.cell)
        press(Key.DirectionCenter)
        assertEquals("א", state.letterAt(cell))
        keyboard.assertIsFocused()

        // Down goes to the key below on screen, and leaves the grid alone.
        val after = state.selection!!.cell
        press(Key.DirectionDown)
        compose.onNodeWithContentDescription("ג").assertIsSelected()
        assertEquals(after, state.selection!!.cell)

        // Back: viewing again, and the arrows move the grid.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithTag("key-mode").assertIsSelected()
        press(Key.DirectionLeft)
        assertEquals(Cell(after.row, after.col - 1), state.selection!!.cell)

        // Typing again starts from the last letter typed.
        press(Key.DirectionCenter)
        compose.onNodeWithContentDescription("א").assertIsSelected()
        keyboard.assertIsFocused()
    }

    @Test
    fun `finishing an entry returns to viewing on the next entry, or on its last cell when it is the last`() {
        val puzzle = Samples.hebrewPuzzle()
        val grid = puzzle.grid
        var state by mutableStateOf(SolveState(grid, puzzle.letters).firstCellState())
        val actions = SolveActions(
            onBack = {},
            onTap = { state = state.tap(it, 0) },
            onTapAt = { cell, t -> state = state.tap(cell, t) },
            onSwitch = { state = state.switchDirection() },
            onLetter = { state = state.input(it) },
            onBackspace = { state = state.backspace() },
            onMove = { dr, dc -> state.move(dr, dc)?.let { state = it; true } ?: false },
            onSelectEntry = { state = state.selectEntry(it) },
            onNextEntry = { state = state.nextEntry(it) },
            onEditClue = { _, _, _ -> },
            loadPicture = { null },
        )
        compose.setContent {
            val inputMode = LocalInputModeManager.current
            LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
            DecrypticTheme(isTv = true) { Surface { SolveScreen(puzzle, state, actions) } }
        }
        compose.waitForIdle()
        val keyboard = compose.onNodeWithTag("keyboard")
        fun press(key: Key, times: Int = 1) {
            keyboard.performKeyInput { repeat(times) { pressKey(key) } }
            compose.waitForIdle()
        }

        // 1 across has five letters: OK starts typing, and four letters later it's still typing.
        val first = grid.across[0]
        press(Key.DirectionCenter)
        repeat(4) { press(Key.DirectionCenter) }
        compose.onNodeWithContentDescription("ק").assertIsSelected()
        assertEquals(first.cells.last(), state.selection!!.cell)

        // The fifth solves it: viewing, with the cursor on the next across entry.
        press(Key.DirectionCenter)
        compose.onNodeWithTag("key-mode").assertIsSelected()
        assertEquals(true, state.isSolved(first))
        assertEquals(grid.across[1].key, state.selectedEntry!!.key)
        assertEquals(grid.across[1].cells.first(), state.selection!!.cell)
        // The arrows move in the grid again.
        press(Key.DirectionLeft)
        assertEquals(grid.across[1].cells[1], state.selection!!.cell)

        // Typing skips cells already filled: with 4 across's third and fourth letters there, the second
        // letter typed goes to the fifth cell.
        val four = grid.across[1]
        compose.runOnUiThread { state = state.withLetters(four.cells[2], four.cells[3]).selectEntry(four) }
        compose.waitForIdle()
        press(Key.DirectionCenter)
        press(Key.DirectionCenter, times = 2)
        assertEquals(four.cells[4], state.selection!!.cell)
        compose.onNodeWithContentDescription("ק").assertIsSelected() // still typing

        // After the last down entry the cursor goes round to the first entry still open (7 across, as
        // 1 across is solved and 4 across is now filled too), viewing.
        press(Key.DirectionCenter)
        assertEquals(true, state.isSolved(four))
        val last = grid.down.last()
        compose.runOnUiThread { state = state.selectEntry(last) }
        compose.waitForIdle()
        press(Key.DirectionCenter)
        repeat(last.length) { press(Key.DirectionCenter) }
        compose.onNodeWithTag("key-mode").assertIsSelected()
        assertEquals(true, state.isSolved(last))
        assertEquals(grid.across[2].key, state.selectedEntry!!.key)
    }

    private fun SolveState.withLetters(vararg cells: Cell): SolveState {
        val l = letters.toMutableList()
        cells.forEach { l[grid.index(it)] = "א" }
        return copy(letters = l)
    }

    @Test
    fun `the keys follow the keyboard layout, with the tools last`() {
        val hebrew = solveKeyRows(hebrew = true, hasPicture = true, modeKey = true)
        assertEquals(SolveKey.Backspace, hebrew[0].last())
        assertEquals(SolveKey.Switch, hebrew[2].last())
        assertEquals(listOf(SolveKey.Mode, SolveKey.Printed, SolveKey.Page, SolveKey.Fix, SolveKey.Guide), hebrew[3])
        // A phone has no modes; without the picture there's nothing to show.
        assertEquals(listOf(SolveKey.Fix, SolveKey.Guide), solveKeyRows(hebrew = false, hasPicture = false)[3])
    }

    @Test
    fun `arrows move to the key next to it on screen, and stop at the edges`() {
        val rows = solveKeyRows(hebrew = true, hasPicture = false, modeKey = true)
        // Along a row, and not past its ends.
        assertEquals(KeyPos(0, 1), neighbour(rows, KeyPos(0, 0), 0, 1))
        assertEquals(KeyPos(0, 0), neighbour(rows, KeyPos(0, 0), 0, -1))
        assertEquals(KeyPos(0, 6), neighbour(rows, KeyPos(0, 6), 0, 1))
        // Up from the top row and down from the bottom one: no move.
        assertEquals(KeyPos(0, 3), neighbour(rows, KeyPos(0, 3), -1, 0))
        assertEquals(KeyPos(3, 1), neighbour(rows, KeyPos(3, 1), 1, 0))
        // ⌫ (top right) is above ל (the last letter of the second row).
        assertEquals(KeyPos(1, 7), neighbour(rows, KeyPos(0, 6), 1, 0))
        // The wide mode key (bottom left) leads up to ב, above it on screen.
        assertEquals(KeyPos(2, 2), neighbour(rows, KeyPos(3, 0), -1, 0))
    }
}

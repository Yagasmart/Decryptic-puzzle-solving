package dev.decryptic.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import dev.decryptic.Samples
import dev.decryptic.model.Cell
import dev.decryptic.model.SolveState
import dev.decryptic.ui.theme.DecrypticTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val celebrationShots: String = System.getProperty("decryptic.screenshots") ?: "build/screenshots"

/** Confetti when the last empty cell is filled, and not when a finished puzzle is opened. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "iw-ldrtl-w960dp-h540dp-land-television-xhdpi")
class CelebrationTest {
    @get:Rule
    val compose = createComposeRule()

    private val grid = Samples.hebrewGrid
    private val whites = (0 until grid.rows * grid.cols).filter { !grid.isBlock(it / grid.cols, it % grid.cols) }

    /** Shows the solve screen with [letters], the cursor on the first white cell, typing from the keyboard. */
    private fun solve(letters: List<String>) {
        var state by mutableStateOf(SolveState(grid, letters).select(Cell(whites.first() / grid.cols, whites.first() % grid.cols)))
        val actions = SolveActions(
            onBack = {}, onTap = {}, onTapAt = { _, _ -> }, onSwitch = {},
            onLetter = { state = state.input(it) }, onBackspace = {},
            onMove = { _, _ -> false }, onSelectEntry = {}, onNextEntry = {}, onEditClue = { _, _, _ -> },
            loadPicture = { null },
        )
        val puzzle = Samples.hebrewPuzzle(letters)
        compose.mainClock.autoAdvance = false
        compose.setContent { DecrypticTheme(isTv = true) { Surface { SolveScreen(puzzle, state, actions) } } }
        compose.mainClock.advanceTimeBy(500)
    }

    @Test
    fun `filling the last cell sets off the confetti, which then goes away`() {
        solve(List(grid.rows * grid.cols) { i -> if (i in whites.drop(1)) "א" else "" })
        compose.onNodeWithTag("confetti").assertDoesNotExist()

        compose.onNodeWithContentDescription("ב").performClick() // the last empty cell
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithTag("confetti").assertExists()
        compose.onNodeWithTag("celebration").assertExists()
        compose.onRoot().captureRoboImage("$celebrationShots/he-tv-solved.png")

        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithTag("confetti").assertDoesNotExist()
        compose.onNodeWithTag("celebration").assertDoesNotExist()
    }

    @Test
    fun `opening a finished puzzle doesn't`() {
        solve(List(grid.rows * grid.cols) { i -> if (i in whites) "א" else "" })
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithTag("confetti").assertDoesNotExist()
        compose.onNodeWithTag("celebration").assertDoesNotExist()
    }
}

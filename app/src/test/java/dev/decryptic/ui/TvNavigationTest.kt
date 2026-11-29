package dev.decryptic.ui

import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import dev.decryptic.Samples
import dev.decryptic.model.Direction
import dev.decryptic.model.EntryKey
import dev.decryptic.model.SolveState
import dev.decryptic.ui.theme.DecrypticTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Drives the solve screen with a TV remote: OK on a cell, then the keyboard, then back to the grid. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "iw-ldrtl-w960dp-h540dp-land-television-xhdpi")
class TvNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `OK on a cell moves focus to the keyboard, typing fills the entry, Back returns to the grid`() {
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
            // A TV has no touch screen: the remote puts the UI in keyboard (non-touch) mode, where keys can take focus.
            val inputMode = LocalInputModeManager.current
            LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
            DecrypticTheme(isTv = true) { Surface { SolveScreen(puzzle, state, actions) } }
        }
        val grid = compose.onNodeWithTag("grid")
        grid.requestFocus()
        grid.assertIsFocused()

        // OK on the selected cell: the entry stays selected and, after the double-press window, focus is on the keyboard.
        grid.performKeyInput { pressKey(Key.DirectionCenter) }
        // Let the double-press window pass, stepping both the Compose clock and Robolectric's paused main looper.
        val firstKey = compose.onNodeWithContentDescription("ק")
        var waited = 0L
        while (waited < 3_000 && runCatching { firstKey.assertIsFocused() }.isFailure) {
            compose.mainClock.advanceTimeBy(50)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            waited += 50
        }
        firstKey.assertIsFocused()
        assertEquals(EntryKey(1, Direction.ACROSS), state.selectedEntry!!.key)

        // Typing with OK on a key fills the entry.
        firstKey.performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        assertEquals("ק", state.letterAt(puzzle.grid.entry(EntryKey(1, Direction.ACROSS))!!.cells.first()))

        // Back from the keyboard returns to the grid rather than leaving the puzzle.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        grid.assertIsFocused()
    }
}

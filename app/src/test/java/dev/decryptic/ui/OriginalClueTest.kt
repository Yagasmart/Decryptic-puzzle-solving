package dev.decryptic.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import dev.decryptic.Samples
import dev.decryptic.model.Area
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

private val shots: String = System.getProperty("decryptic.screenshots") ?: "build/screenshots"

/**
 * A page with the across clues printed down its right side, and the puzzle as on-device reading leaves
 * it: each clue located on the page, and 9 across misread.
 */
private fun readFromPage(): Pair<Puzzle, Bitmap> {
    val w = 1080
    val h = 1400
    val page = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(page)
    canvas.drawColor(Color.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 34f; textAlign = Paint.Align.RIGHT }
    var y = 60f
    val clues = Samples.hebrewClues.map { clue ->
        if (clue.direction != Direction.ACROSS) return@map clue
        val line = "${clue.number}. ${clue.text} ${clue.enumeration}"
        canvas.drawText(line, w - 40f, y + 34f, paint)
        val area = Area((w - 40f - paint.measureText(line)) / w, y / h, (w - 40f) / w, (y + 46f) / h)
        y += 56f
        val text = if (clue.number == 9) "מכונה שעושה הבל לכר" else clue.text
        clue.copy(text = text, areas = listOf(area))
    }
    return Samples.hebrewPuzzle().copy(clues = clues, imageFile = "page.jpg") to page
}

/** The solve screen on [puzzle], with the cursor on an entry the test can change. */
private class Solving(val puzzle: Puzzle, page: Bitmap) {
    var state by mutableStateOf(SolveState(puzzle.grid, puzzle.letters))
    val actions = SolveActions(
        onBack = {}, onTap = {}, onTapAt = { _, _ -> }, onSwitch = {}, onLetter = {}, onBackspace = {},
        onMove = { _, _ -> false }, onSelectEntry = {}, onNextEntry = {},
        loadPicture = { page },
    )

    fun select(number: Int) {
        state = state.selectEntry(puzzle.grid.entry(EntryKey(number, Direction.ACROSS))!!)
    }
}

/** The clue bar always shows both the clue's text, as read, and the clue as printed; no key to press. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class OriginalClueTest {
    @get:Rule
    val compose = createComposeRule()

    private val inBar = hasAnyAncestor(hasTestTag("clueBar"))

    private fun show(tv: Boolean, puzzle: Puzzle, page: Bitmap, number: Int): Solving {
        val s = Solving(puzzle, page)
        s.select(number)
        compose.setContent { DecrypticTheme(isTv = tv) { Surface { SolveScreen(s.puzzle, s.state, s.actions) } } }
        compose.waitForIdle()
        return s
    }

    private fun showsTextAndPrint(tv: Boolean, name: String) {
        val (puzzle, page) = readFromPage()
        show(tv, puzzle, page, 9)
        // 9 across was misread: the text says one thing, the print under it the right one.
        compose.onNode(hasText("מכונה שעושה הבל לכר", substring = true) and inBar).assertIsDisplayed()
        compose.onNode(hasTestTag("clueImage") and inBar).assertIsDisplayed()
        compose.onRoot().captureRoboImage("$shots/$name.png")
    }

    @Test
    @Config(qualifiers = "iw-ldrtl-w400dp-h860dp-xxhdpi")
    fun `phone always shows the clue's text and print`() = showsTextAndPrint(tv = false, name = "he-phone-solve-original")

    @Test
    @Config(qualifiers = "iw-ldrtl-w960dp-h540dp-land-television-xhdpi")
    fun `tv always shows the clue's text and print`() = showsTextAndPrint(tv = true, name = "he-tv-solve-original")

    @Test
    @Config(qualifiers = "iw-ldrtl-w960dp-h540dp-land-television-xhdpi")
    fun `a clue that wasn't read shows the part of the page it's in`() {
        val (puzzle, page) = readFromPage()
        val unread = puzzle.copy(clues = puzzle.clues.filterNot { it.number == 9 && it.direction == Direction.ACROSS })
        show(tv = true, puzzle = unread, page = page, number = 9)
        compose.onNode(hasText("ההגדרה לא נקראה", substring = true) and inBar).assertIsDisplayed()
        compose.onNode(hasTestTag("clueImage") and inBar).assertIsDisplayed()
        compose.onRoot().captureRoboImage("$shots/he-tv-solve-unread.png")
    }

    @Test
    @Config(qualifiers = "iw-ldrtl-w400dp-h860dp-xxhdpi")
    fun `on a phone the grid stays put from clue to clue`() {
        val (puzzle, page) = readFromPage()
        val s = show(tv = false, puzzle = puzzle, page = page, number = 11) // a short clue
        fun gridBounds() = compose.onNodeWithTag("grid").fetchSemanticsNode().boundsInRoot
        val before = gridBounds()
        s.select(21) // a long one
        compose.waitForIdle()
        assertEquals(before, gridBounds())
    }
}

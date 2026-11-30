package dev.decryptic.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import dev.decryptic.Samples
import dev.decryptic.model.Area
import dev.decryptic.model.Direction
import dev.decryptic.model.EntryKey
import dev.decryptic.model.Puzzle
import dev.decryptic.model.SolveState
import dev.decryptic.ui.theme.DecrypticTheme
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

private class Solving(puzzle: Puzzle, page: Bitmap) {
    val puzzle = puzzle
    var state = SolveState(puzzle.grid, puzzle.letters).selectEntry(puzzle.grid.entry(EntryKey(9, Direction.ACROSS))!!)
    val actions = SolveActions(
        onBack = {}, onTap = {}, onTapAt = { _, _ -> }, onSwitch = {}, onLetter = {}, onBackspace = {},
        onMove = { _, _ -> false }, onSelectEntry = {}, onNextEntry = {}, onEditClue = { _, _, _ -> },
        loadPicture = { page },
    )
}

/** "Original" on the clue bar shows the clue as printed; fixing a clue shows it too. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class OriginalClueTest {
    @get:Rule
    val compose = createComposeRule()

    private fun showOriginal(tv: Boolean, name: String) {
        val (puzzle, page) = readFromPage()
        val s = Solving(puzzle, page)
        compose.setContent { DecrypticTheme(isTv = tv) { Surface { SolveScreen(s.puzzle, s.state, s.actions) } } }
        compose.onNodeWithTag("originalClue").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("clueImage").assertIsDisplayed()
        compose.onRoot().captureRoboImage("$shots/$name.png")
    }

    @Test
    @Config(qualifiers = "iw-ldrtl-w400dp-h860dp-xxhdpi")
    fun `phone shows the printed clue in the clue bar`() = showOriginal(tv = false, name = "he-phone-solve-original")

    @Test
    @Config(qualifiers = "iw-ldrtl-w960dp-h540dp-land-television-xhdpi")
    fun `tv shows the printed clue, and beside the text when fixing it`() {
        showOriginal(tv = true, name = "he-tv-solve-original")
        compose.onNodeWithContentDescription("עריכת הגדרה").performClick()
        compose.waitForIdle()
        val inDialog = hasAnyAncestor(isDialog())
        compose.onNode(hasText("מכונה שעושה הבל לכר", substring = true) and inDialog).assertIsDisplayed()
        compose.onNode(hasTestTag("clueImage") and inDialog).assertIsDisplayed()
        compose.onNode(isDialog()).captureRoboImage("$shots/he-tv-edit-clue.png")
    }
}

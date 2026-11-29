package dev.decryptic.ui

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.isDialog
import com.github.takahirom.roborazzi.captureRoboImage
import dev.decryptic.Samples
import dev.decryptic.model.SolveState
import dev.decryptic.ui.theme.DecrypticTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val guideShots: String = System.getProperty("decryptic.screenshots") ?: "build/screenshots"

private fun noActions() = SolveActions({}, {}, { _, _ -> }, {}, {}, {}, { _, _ -> false }, {}, {}, { _, _, _ -> }, { null })

abstract class SolveGuideBase(private val tv: Boolean, private val prefix: String) {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `shows once, closes with Got it, and opens again from the help button`() {
        val puzzle = Samples.hebrewPuzzle()
        var dismissed = 0
        compose.setContent {
            DecrypticTheme(isTv = tv) {
                Surface {
                    SolveScreen(
                        puzzle,
                        SolveState(puzzle.grid, puzzle.letters).firstCellState(),
                        noActions(),
                        showGuide = true,
                        onGuideDismissed = { dismissed++ },
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("guide").assertIsDisplayed()
        compose.onNode(isDialog()).captureRoboImage("$guideShots/$prefix-guide.png")

        compose.onNodeWithText("הבנתי").performClick()
        compose.waitForIdle()
        assertEquals(1, dismissed)
        assertEquals(0, compose.onAllNodes(isDialog()).fetchSemanticsNodes().size)

        compose.onNodeWithContentDescription("איך פותרים").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("guide").assertIsDisplayed()
        compose.onRoot().captureRoboImage("$guideShots/$prefix-guide-behind.png")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "iw-ldrtl-w400dp-h860dp-xxhdpi")
class PhoneSolveGuideTest : SolveGuideBase(tv = false, prefix = "he-phone")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "iw-ldrtl-w960dp-h540dp-land-television-xhdpi")
class TvSolveGuideTest : SolveGuideBase(tv = true, prefix = "he-tv")

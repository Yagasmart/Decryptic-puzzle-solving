package dev.decryptic.ui

import androidx.compose.material3.Surface
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import dev.decryptic.ui.theme.DecrypticTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val entryShots: String = System.getProperty("decryptic.screenshots") ?: "build/screenshots"

/** The built-in text keyboard used on TV: Hebrew by default, switchable to English. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "iw-ldrtl-w960dp-h540dp-land-television-xhdpi")
class TextEntryTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `types Hebrew by default, switches to English, edits the second field and saves`() {
        var saved: List<String>? = null
        compose.setContent {
            DecrypticTheme(isTv = true) {
                Surface {
                    TextEntryDialog(
                        title = "1 מאוזן",
                        fields = listOf(TextFieldSpec("הגדרה", ""), TextFieldSpec("אורך", "")),
                        onSave = { saved = it },
                        onDismiss = {},
                    )
                }
            }
        }
        fun key(label: String) = compose.onNodeWithContentDescription(label).performClick()

        listOf("ש", "ל", "ו", "ם").forEach(::key)
        key("רווח")
        compose.onNode(isDialog()).captureRoboImage("$entryShots/he-tv-text-entry.png")

        key("מעבר לאנגלית")
        listOf("a", "b").forEach(::key)
        key("מחיקת אות")
        compose.waitForIdle()
        compose.onNode(isDialog()).captureRoboImage("$entryShots/he-tv-text-entry-english.png")

        // The second field: the length mark.
        compose.onNodeWithTag("field1").performClick()
        listOf("(", "4", ",", "3", ")").forEach(::key)
        compose.onNodeWithText("שמירה").performClick()
        compose.waitForIdle()

        assertEquals(listOf("שלום a", "(4,3)"), saved)
    }
}

package dev.decryptic

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The opening animation: when it plays, and that any button or tap ends it without reaching the app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "iw-ldrtl-w960dp-h540dp-land-television-xhdpi")
class LaunchIntroTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun open(action: String = Intent.ACTION_MAIN): ActivityScenario<MainActivity> {
        // Step through the animation by hand: left running, it would be over before the first check.
        compose.mainClock.autoAdvance = false
        val intent = Intent(ApplicationProvider.getApplicationContext<Context>(), MainActivity::class.java).setAction(action)
        return ActivityScenario.launch<MainActivity>(intent).also { pass(100) }
    }

    /** Lets time pass, frame by frame, with the main thread's queue running too (presses arrive through it). */
    private fun pass(millis: Long) = repeat((millis / 50).toInt()) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.mainClock.advanceTimeBy(50)
    }

    private fun ActivityScenario<MainActivity>.press(key: Int, action: Int) =
        onActivity { it.dispatchKeyEvent(KeyEvent(action, key)) }

    private val intro get() = compose.onNodeWithTag("launchIntro")
    private val home get() = compose.onNodeWithText("שליחה מהטלפון") // the button OK would press

    @Test
    fun `OK ends the animation, and doesn't press the button under it`() {
        open().use { app ->
            intro.assertIsDisplayed()
            // The end of the press that opened the app isn't one of ours.
            app.press(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP)
            pass(400)
            intro.assertIsDisplayed()

            app.press(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN)
            app.press(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP)
            pass(600)
            intro.assertDoesNotExist()
            home.assertIsDisplayed()
        }
    }

    @Test
    fun `Back ends the animation, not the app`() {
        open().use { app ->
            app.press(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_DOWN)
            app.press(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_UP)
            pass(600)
            intro.assertDoesNotExist()
            home.assertIsDisplayed()
            app.onActivity { check(!it.isFinishing) }
        }
    }

    @Test
    fun `a tap ends the animation`() {
        open().use {
            intro.performClick()
            pass(600)
            intro.assertDoesNotExist()
            home.assertIsDisplayed()
        }
    }

    @Test
    fun `it doesn't play when a picture is opened with the app`() {
        open(Intent.ACTION_VIEW).use { intro.assertDoesNotExist() }
    }

    @Test
    fun `it doesn't play again when the app is rebuilt, as for a language change`() {
        open().use { app ->
            intro.assertIsDisplayed()
            app.recreate()
            pass(100)
            intro.assertDoesNotExist()
        }
    }
}

package dev.decryptic.ui

import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import dev.decryptic.Samples
import dev.decryptic.TestPages
import dev.decryptic.imaging.GridDetector
import dev.decryptic.imaging.LumaImage
import dev.decryptic.imaging.TitleStrip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.decryptic.data.AppLanguage
import dev.decryptic.model.Clue
import dev.decryptic.model.Direction
import dev.decryptic.ui.theme.DecrypticTheme
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private val dir: String = System.getProperty("decryptic.screenshots") ?: "build/screenshots"

private fun LumaImage.toBitmap(): Bitmap {
    val argb = IntArray(width * height) { i ->
        val v = data[i].toInt() and 0xFF
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    return Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888)
}

/** A draft as the view model builds it, from the real sample picture if available, else a synthetic page. */
private fun sampleDraft(): Draft {
    val luma: LumaImage = TestPages.realSample() ?: TestPages.renderPage(Samples.hebrewPattern).first
    val candidates = GridDetector.findCandidates(luma).map { it.toNorm(luma.width, luma.height) }
    val crop = candidates.first()
    val detection = GridDetector.detect(luma, crop.toPixels(luma.width, luma.height))
    assertNotNull(detection)
    val titleRect = TitleStrip.find(luma, detection!!.bounds)
    return Draft(File("sample.img"), luma.toBitmap(), luma, candidates, 0, crop, detection, titleRect = titleRect)
}

/** The printed title picture, as the app saves it. */
internal fun sampleTitleImage(): ImageBitmap {
    val d = sampleDraft()
    val r = d.titleRect!!
    return Bitmap.createBitmap(d.bitmap, r.left, r.top, r.width, r.height).asImageBitmap()
}

private fun withClues(d: Draft): Draft {
    val clues = Samples.hebrewClues.filterNot { it.number == 16 && it.direction == Direction.DOWN }
    return d.copy(
        clues = clues,
        title = "תרתי משמע",
        clueStatus = ClueStatus.Done(notes = "16 מאונך חתוך בתמונה.", unmatched = listOf(Clue(22, Direction.ACROSS, "?"))),
    )
}

private val noHome = HomeActions({}, {}, {}, {}, {}, {}, loadTitleImage = { p -> if (p.titleImageFile != null) sampleTitleImage() else null })

@Composable
private fun clues(d: Draft, hasApiKey: Boolean) = CluesScreen(
    draft = d,
    hasApiKey = hasApiKey,
    onRead = {},
    onReadDevice = {},
    onEdit = { _, _, _ -> },
    onTitle = {},
    onSettings = {},
    onFinish = {},
    onBack = {},
)

abstract class ScreensBase(private val tv: Boolean, private val prefix: String) {
    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { DecrypticTheme(isTv = tv) { Surface { content() } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$dir/$prefix-$name.png")
    }

    @Test fun home() {
        val p1 = Samples.hebrewPuzzle().copy(id = "a")
        val p2 = Samples.hebrewPuzzle(List(121) { if (it % 3 == 0) "א" else "" }).copy(id = "b", title = "Cryptic No. 12", rightToLeft = false)
        // Read without an API key: no text title, so the printed title is shown as a picture.
        val p3 = Samples.hebrewPuzzle().copy(id = "c", title = "", titleImageFile = "c-title.png")
        shot("home") { HomeScreen(listOf(p3, p1, p2), actions = noHome) }
    }

    @Test fun crop() {
        val d = sampleDraft()
        shot("crop") { CropScreen(d, busy = false, onCrop = {}, onNextCandidate = {}, onDetect = {}, onBack = {}) }
    }

    @Test fun gridEdit() {
        val d = sampleDraft()
        shot("grid") { GridEditScreen(d, {}, { _, _ -> }, {}, {}, {}) }
    }

    @Test fun clues() {
        val d = withClues(sampleDraft())
        shot("clues") { clues(d, hasApiKey = true) }
    }

    @Test fun cluesNoKey() {
        val d = sampleDraft()
        shot("clues-no-key") { clues(d, hasApiKey = false) }
    }

    @Test fun cluesReadOnDevice() {
        val d = withClues(sampleDraft()).copy(title = "", clueStatus = ClueStatus.Done("", emptyList(), onDevice = true))
        shot("clues-device") { clues(d, hasApiKey = false) }
    }

    @Test fun settings() {
        shot("settings") { SettingsScreen("", AppLanguage.HEBREW, {}, {}, {}, {}) }
    }

    @Test fun receive() {
        shot("receive") { ReceiveScreen(ReceiveState(listOf("http://192.168.1.23:8080/k7m2qa")), onBack = {}) }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xxhdpi")
class PhoneScreensTest : ScreensBase(tv = false, prefix = "phone")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-land-television-xhdpi")
class TvScreensTest : ScreensBase(tv = true, prefix = "tv")

/** The default: Hebrew, right to left. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "iw-ldrtl-w400dp-h860dp-xxhdpi")
class PhoneScreensHebrewTest : ScreensBase(tv = false, prefix = "he-phone")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "iw-ldrtl-w960dp-h540dp-land-television-xhdpi")
class TvScreensHebrewTest : ScreensBase(tv = true, prefix = "he-tv")

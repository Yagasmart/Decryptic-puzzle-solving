package dev.decryptic.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import dev.decryptic.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private val launchShots: String = System.getProperty("decryptic.screenshots") ?: "build/screenshots"

/** What shows while the app starts (Android 11 and older): the logo on navy, at TV and phone sizes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30])
class LaunchScreenTest {
    private fun render(name: String, widthPx: Int, heightPx: Int): Bitmap {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val drawable = context.getDrawable(R.drawable.launch_background)!!
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, widthPx, heightPx)
        drawable.draw(Canvas(bitmap))
        File(launchShots).mkdirs()
        File(launchShots, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    /** Pixels (every 4th, both ways) that aren't the navy background: the logo. */
    private fun logoPixels(b: Bitmap): Int =
        (0 until b.height step 4).sumOf { y -> (0 until b.width step 4).count { x -> b.getPixel(x, y) != NAVY } }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
    fun `tv shows the logo on navy`() {
        val b = render("tv-launch", 1920, 1080)
        assertEquals(NAVY, b.getPixel(10, 10))
        assertEquals(true, logoPixels(b) > 200)
    }

    @Test
    @Config(qualifiers = "w400dp-h860dp-xxhdpi")
    fun `phone shows the logo on navy`() {
        val b = render("phone-launch", 1200, 2580)
        assertEquals(NAVY, b.getPixel(10, 10))
        assertEquals(true, logoPixels(b) > 100)
    }

    private companion object {
        const val NAVY = 0xFF1F2A44.toInt()
    }
}

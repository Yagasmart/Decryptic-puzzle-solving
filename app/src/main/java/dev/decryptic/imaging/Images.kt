package dev.decryptic.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** Android-side picture handling: copying, decoding at a sensible size, and encoding for the API. */
object Images {
    /** Largest side kept in memory; enough for small clue print, small enough for TVs. */
    const val MAX_DECODE = 2400

    fun copyToCache(context: Context, uri: Uri): File {
        val dir = File(context.cacheDir, "imports").apply { mkdirs() }
        val file = File(dir, "import-${System.currentTimeMillis()}.img")
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Cannot open $uri" }
            file.outputStream().use { input.copyTo(it) }
        }
        return file
    }

    /** Decodes [file] with its EXIF rotation applied, the longest side at most [maxDim] pixels. */
    fun decode(file: File, maxDim: Int = MAX_DECODE): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp = BitmapFactory.decodeFile(file.path, opts) ?: return null
        val longest = max(bmp.width, bmp.height)
        if (longest > maxDim) {
            val s = maxDim.toFloat() / longest
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * s).roundToInt(), (bmp.height * s).roundToInt(), true)
        }
        val rotation = runCatching {
            when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (rotation != 0f) {
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation) }, true)
        }
        if (bmp.config != Bitmap.Config.ARGB_8888) bmp = bmp.copy(Bitmap.Config.ARGB_8888, false)
        return bmp
    }

    fun toLuma(bitmap: Bitmap): LumaImage {
        val px = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(px, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return LumaImage.fromArgb(bitmap.width, bitmap.height, px)
    }

    /** PNG of [region], scaled down so the longest side is at most [maxDim]; for crisp print like titles. */
    fun png(bitmap: Bitmap, region: IntRect, maxDim: Int = 1200): ByteArray =
        encode(bitmap, region, maxDim, Bitmap.CompressFormat.PNG, 100)

    /** JPEG of [region] (whole bitmap when null), scaled down so the longest side is at most [maxDim]. */
    fun jpeg(bitmap: Bitmap, region: IntRect? = null, maxDim: Int = 2000, quality: Int = 88): ByteArray =
        encode(bitmap, region, maxDim, Bitmap.CompressFormat.JPEG, quality)

    private fun encode(bitmap: Bitmap, region: IntRect?, maxDim: Int, format: Bitmap.CompressFormat, quality: Int): ByteArray {
        val r = (region ?: IntRect(0, 0, bitmap.width, bitmap.height)).clampTo(bitmap.width, bitmap.height)
        var part = if (r.left == 0 && r.top == 0 && r.width == bitmap.width && r.height == bitmap.height) {
            bitmap
        } else {
            Bitmap.createBitmap(bitmap, r.left, r.top, max(1, r.width), max(1, r.height))
        }
        val longest = max(part.width, part.height)
        if (longest > maxDim) {
            val s = maxDim.toFloat() / longest
            part = Bitmap.createScaledBitmap(part, max(1, (part.width * s).roundToInt()), max(1, (part.height * s).roundToInt()), true)
        }
        return ByteArrayOutputStream().also { part.compress(format, quality, it) }.toByteArray()
    }
}

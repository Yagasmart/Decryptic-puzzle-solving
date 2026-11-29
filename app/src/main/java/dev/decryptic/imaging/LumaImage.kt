package dev.decryptic.imaging

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Pixel rectangle; [right] and [bottom] are exclusive. */
data class IntRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val area: Long get() = width.toLong() * height

    fun clampTo(w: Int, h: Int) = IntRect(
        left.coerceIn(0, w), top.coerceIn(0, h), right.coerceIn(0, w), bottom.coerceIn(0, h),
    )

    fun toNorm(w: Int, h: Int) = NormRect(
        left.toFloat() / w, top.toFloat() / h, right.toFloat() / w, bottom.toFloat() / h,
    )
}

/** Rectangle in fractions (0..1) of an image's width and height, independent of resolution. */
data class NormRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun toPixels(w: Int, h: Int) = IntRect(
        (left * w).roundToInt(), (top * h).roundToInt(), (right * w).roundToInt(), (bottom * h).roundToInt(),
    ).clampTo(w, h)

    /** Keeps the rectangle inside the image and at least [minSize] wide and high. */
    fun normalized(minSize: Float = 0.02f): NormRect {
        var l = min(left, right).coerceIn(0f, 1f)
        var r = max(left, right).coerceIn(0f, 1f)
        var t = min(top, bottom).coerceIn(0f, 1f)
        var b = max(top, bottom).coerceIn(0f, 1f)
        if (r - l < minSize) { r = min(1f, l + minSize); l = r - minSize }
        if (b - t < minSize) { b = min(1f, t + minSize); t = b - minSize }
        return NormRect(l, t, r, b)
    }

    companion object {
        val FULL = NormRect(0f, 0f, 1f, 1f)
    }
}

/** An 8-bit grayscale image (0 = black, 255 = white). Platform independent so detection can be unit tested. */
class LumaImage(val width: Int, val height: Int, val data: ByteArray) {
    init {
        require(data.size == width * height) { "Expected ${width * height} pixels, got ${data.size}" }
    }

    operator fun get(x: Int, y: Int): Int = data[y * width + x].toInt() and 0xFF

    fun crop(rect: IntRect): LumaImage {
        val r = rect.clampTo(width, height)
        val out = ByteArray(r.width * r.height)
        for (y in 0 until r.height) {
            System.arraycopy(data, (r.top + y) * width + r.left, out, y * r.width, r.width)
        }
        return LumaImage(r.width, r.height, out)
    }

    /**
     * Shrinks the image by an integer [factor]. With [darkest] each output pixel is the darkest of its
     * block, which keeps thin grid lines visible; otherwise blocks are averaged.
     */
    fun shrink(factor: Int, darkest: Boolean): LumaImage {
        if (factor <= 1) return this
        val w = ceil(width / factor.toDouble()).toInt()
        val h = ceil(height / factor.toDouble()).toInt()
        val out = ByteArray(w * h)
        for (oy in 0 until h) {
            for (ox in 0 until w) {
                var acc = if (darkest) 255 else 0
                var n = 0
                val y1 = min(height, (oy + 1) * factor)
                val x1 = min(width, (ox + 1) * factor)
                for (y in oy * factor until y1) {
                    for (x in ox * factor until x1) {
                        val v = this[x, y]
                        if (darkest) { if (v < acc) acc = v } else acc += v
                        n++
                    }
                }
                out[oy * w + ox] = (if (darkest) acc else acc / max(1, n)).toByte()
            }
        }
        return LumaImage(w, h, out)
    }

    companion object {
        /** From packed ARGB pixels (as returned by Bitmap.getPixels or BufferedImage.getRGB). */
        fun fromArgb(width: Int, height: Int, argb: IntArray): LumaImage {
            val out = ByteArray(width * height)
            for (i in out.indices) {
                val p = argb[i]
                val a = (p ushr 24) and 0xFF
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                var l = (r * 299 + g * 587 + b * 114) / 1000
                // Transparent pixels count as white paper.
                if (a < 255) l = (l * a + 255 * (255 - a)) / 255
                out[i] = l.toByte()
            }
            return LumaImage(width, height, out)
        }
    }
}

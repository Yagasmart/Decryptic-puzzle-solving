package dev.decryptic.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.Log
import com.googlecode.tesseract.android.TessBaseAPI
import dev.decryptic.claude.ClueReadResult
import dev.decryptic.imaging.ClueColumns
import dev.decryptic.imaging.IntRect
import dev.decryptic.model.Grid
import dev.decryptic.ocr.OcrClueParser.OcrLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Reads the clue text on the device with Tesseract and its Hebrew model: free, offline and private, but
 * less accurate than Claude (on a crisp screenshot, about one clue in five has a wrong letter or mark).
 */
class DeviceClueReader(private val context: Context) {

    suspend fun read(bitmap: Bitmap, layout: ClueColumns.Layout, scale: Float, grid: Grid): ClueReadResult =
        withContext(Dispatchers.Default) {
            if (layout.columns.isEmpty()) return@withContext ClueReadResult.Failure(ClueReadResult.Reason.DEVICE_FAILED, "no clue text found")
            val started = SystemClock.elapsedRealtime()
            val tess = TessBaseAPI()
            try {
                val dataDir = ensureModel()
                if (!tess.init(dataDir.path, LANGUAGE, TessBaseAPI.OEM_LSTM_ONLY)) {
                    return@withContext ClueReadResult.Failure(ClueReadResult.Reason.DEVICE_FAILED, "OCR engine didn't start")
                }
                tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK
                val columns = layout.columns.map { column -> recognize(tess, bitmap, column, layout.banners, scale) }
                columns.forEachIndexed { i, lines -> Log.i(TAG, "column ${i + 1}: ${lines.size} lines, ${lines.count { it.box != null }} placed") }
                val clues = OcrClueParser.readLines(columns, grid, bitmap.width, bitmap.height)
                Log.i(TAG, "read ${clues.size} clues on the device in ${SystemClock.elapsedRealtime() - started} ms")
                ClueReadResult.Success(clues, title = "", notes = "")
            } catch (e: Exception) {
                Log.w(TAG, "on-device reading failed", e)
                ClueReadResult.Failure(ClueReadResult.Reason.DEVICE_FAILED, e.message.orEmpty())
            } finally {
                tess.recycle()
            }
        }

    /**
     * OCR of one column: banners painted out, enlarged so the print is a size Tesseract reads well. Each
     * line comes with where it is on the page, so the clue can be shown as printed.
     */
    private fun recognize(tess: TessBaseAPI, page: Bitmap, r: IntRect, banners: List<IntRect>, scale: Float): List<OcrLine> {
        val crop = Bitmap.createBitmap(page, r.left, r.top, max(1, r.width), max(1, r.height)).copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(crop)
        val white = Paint().apply { color = Color.WHITE }
        for (b in banners) {
            // Only where the banner overlaps this column.
            val left = maxOf(b.left, r.left) - r.left
            val right = minOf(b.right, r.right) - r.left
            val top = maxOf(b.top, r.top) - r.top
            val bottom = minOf(b.bottom, r.bottom) - r.top
            if (right > left && bottom > top) canvas.drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), white)
        }
        val big = Bitmap.createScaledBitmap(crop, (crop.width * scale).roundToInt(), (crop.height * scale).roundToInt(), true)
        tess.setImage(big)
        val text = tess.utF8Text.orEmpty() // runs the recognition
        val sx = big.width / crop.width.toFloat()
        val sy = big.height / crop.height.toFloat()
        val lines = mutableListOf<OcrLine>()
        tess.resultIterator?.let { it ->
            try {
                it.begin()
                do {
                    val line = it.getUTF8Text(LINE)?.trim().orEmpty()
                    if (line.isEmpty()) continue
                    val b = it.getBoundingRect(LINE)
                    val box = IntRect(
                        r.left + floor(b.left / sx).toInt(), r.top + floor(b.top / sy).toInt(),
                        r.left + ceil(b.right / sx).toInt(), r.top + ceil(b.bottom / sy).toInt(),
                    )
                    lines += OcrLine(line, box)
                } while (it.next(LINE))
            } finally {
                it.delete()
            }
        }
        tess.clear()
        if (big !== crop) big.recycle()
        crop.recycle()
        // Should the line iterator give nothing, keep the text (without positions).
        return lines.ifEmpty { text.lines().map { OcrLine(it) } }
    }

    /** Tesseract reads its model from a file, so copy it out of the APK once. */
    private fun ensureModel(): File {
        val root = File(context.filesDir, "tesseract/$MODEL_VERSION")
        val model = File(root, "tessdata/$LANGUAGE.traineddata")
        if (!model.exists() || model.length() == 0L) {
            model.parentFile?.mkdirs()
            val tmp = File(model.path + ".tmp")
            context.assets.open("tessdata/$LANGUAGE.traineddata").use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(model)
        }
        return root
    }

    private companion object {
        const val TAG = "Decryptic"
        const val LANGUAGE = "heb"
        const val LINE = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
        /** Bump when the bundled model changes, so the new one is copied out. */
        const val MODEL_VERSION = "best-1"
    }
}

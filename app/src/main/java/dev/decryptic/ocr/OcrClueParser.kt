package dev.decryptic.ocr

import dev.decryptic.imaging.IntRect
import dev.decryptic.model.Area
import dev.decryptic.model.Clue
import dev.decryptic.model.Direction
import dev.decryptic.model.Entry
import dev.decryptic.model.Grid

/**
 * Turns OCR text of the clue columns into numbered clues.
 *
 * OCR gets the words right far more often than the clue numbers (it tends to drop the first digit of
 * "11." or "20."), so the numbers are not trusted: the clues are read in order under the "מאוזן" (across)
 * and "מאונך" (down) headings and matched to the grid's entries in order, using each printed length,
 * such as "(4,3)", and any digit that survived as checks.
 */
object OcrClueParser {
    /** One line of OCR text and where it was found in the picture, in pixels (null when unknown). */
    data class OcrLine(val text: String, val box: IntRect? = null)

    /** [boxes]: where the clue is printed, one box per column it runs over. */
    data class RawClue(val direction: Direction?, val numberHint: Int?, val text: String, val boxes: List<IntRect> = emptyList())

    private val NUMBERED = Regex("""^\s*(\d{1,2})\s*[.,]\s*""")
    private val BARE_NUMBER = Regex("""^\s*(\d{1,2})\s+(?=\D)""")
    private val LENGTH = Regex("""\(\s*\d[\d\s,\-–]*\)""")
    private val MARK = Regex("""\(\s*(?:\d[\d\s,\-–]*|[^\d()\s]{1,3})\s*\)""")

    /** Splits each column's text (in reading order) into clues. */
    fun parse(columns: List<String>): List<RawClue> = parseLines(columns.map(::toLines))

    private fun toLines(text: String) = text.lines().map { OcrLine(it) }

    /** Splits each column's lines (in reading order) into clues, noting where each clue's lines are. */
    fun parseLines(columns: List<List<OcrLine>>): List<RawClue> {
        val out = mutableListOf<Builder>()
        var direction: Direction? = null
        var current: Builder? = null
        for ((columnIndex, column) in columns.withIndex()) {
            for (ocrLine in column) {
                val line = ocrLine.text.trim()
                if (line.isEmpty()) continue
                val heading = heading(line)
                if (heading != null) {
                    direction = heading
                    current = null
                    continue
                }
                val numbered = NUMBERED.find(line)
                val bare = if (numbered == null) BARE_NUMBER.find(line) else null
                // A bare "9 text" only starts a clue once the previous clue is complete; otherwise it's
                // more likely the end of that clue (e.g. a number in its text).
                if (numbered != null || (bare != null && (current == null || current.done))) {
                    val m = numbered ?: bare!!
                    current = Builder(direction, m.groupValues[1].toIntOrNull(), StringBuilder(line.substring(m.range.last + 1)))
                    current.addBox(ocrLine.box, columnIndex)
                    out += current
                } else if (current != null && !current.done) {
                    // A clue never continues after its length mark, so anything after it is not clue text.
                    val joinTight = current.text.endsWith("-") || current.text.endsWith("־")
                    current.text.append(if (joinTight) "" else " ").append(line)
                    current.addBox(ocrLine.box, columnIndex)
                }
                if (current != null && LENGTH.containsMatchIn(current.text)) current.done = true
            }
        }
        return out.map { RawClue(it.direction, it.number, it.text.toString().trim(), it.boxes) }
    }

    private class Builder(val direction: Direction?, val number: Int?, val text: StringBuilder) {
        var done = false
        val boxes = mutableListOf<IntRect>()
        private var boxColumn = -1

        /** Lines in the same column make one box; a clue that carries on in the next column gets a second. */
        fun addBox(box: IntRect?, column: Int) {
            if (box == null) return
            if (column == boxColumn && boxes.isNotEmpty()) {
                val b = boxes.last()
                boxes[boxes.lastIndex] = IntRect(minOf(b.left, box.left), minOf(b.top, box.top), maxOf(b.right, box.right), maxOf(b.bottom, box.bottom))
            } else {
                boxes += box
            }
            boxColumn = column
        }
    }

    private fun heading(line: String): Direction? {
        val compact = line.replace(Regex("""[\s:.]"""), "")
        if (compact.length > 8) return null
        return when {
            "מאוזן" in compact -> Direction.ACROSS
            "מאונך" in compact -> Direction.DOWN
            else -> null
        }
    }

    /** Clue text and its length marks, e.g. "סקופ: קלינטון אשכנזי" and "(ש) (5)". */
    fun split(text: String): Pair<String, String> {
        val marks = MARK.findAll(text).map { it.value.replace(Regex("""\s+"""), "") }.toList()
        val body = MARK.replace(text, " ")
            .replace(Regex("""(?<=\S)\*(?=\S)"""), "־") // OCR reads a maqaf as '*'
            .replace(Regex("""\s+"""), " ")
            .trim()
        return body to marks.joinToString(" ")
    }

    /** Total letters given by the printed length mark, e.g. "(4,3)" → 7; null when there is none. */
    fun printedLength(text: String): Int? {
        val m = LENGTH.find(text) ?: return null
        val digits = Regex("""\d+""").findAll(m.value).map { it.value.toInt() }.toList()
        return digits.sum().takeIf { digits.isNotEmpty() }
    }

    /** Parses the columns and files the clues under the grid's entries. */
    fun read(columns: List<String>, grid: Grid): List<Clue> = readLines(columns.map(::toLines), grid, 1, 1)

    /**
     * Parses the columns' lines and files the clues under the grid's entries, with where each is printed
     * as fractions of the [pageWidth] × [pageHeight] picture.
     */
    fun readLines(columns: List<List<OcrLine>>, grid: Grid, pageWidth: Int, pageHeight: Int): List<Clue> {
        val raw = parseLines(columns)
        // Both headings must have been read; if one was misread, file all the clues in grid order instead
        // (all across clues come first, then the down ones), which the alignment handles just as well.
        val haveDirections = raw.any { it.direction == Direction.ACROSS } && raw.any { it.direction == Direction.DOWN }
        val pairs = if (haveDirections) {
            align(raw.filter { it.direction != Direction.DOWN }, grid.across) +
                align(raw.filter { it.direction == Direction.DOWN }, grid.down)
        } else {
            align(raw, grid.across + grid.down)
        }
        val w = pageWidth.toFloat()
        val h = pageHeight.toFloat()
        return pairs.map { (r, e) ->
            val (body, marks) = split(r.text)
            val areas = r.boxes.map { b -> Area(b.left / w, b.top / h, b.right / w, b.bottom / h).clamped() }
            Clue(e.number, e.direction, body, marks, areas)
        }.sortedWith(compareBy({ it.direction }, { it.number }))
    }

    /**
     * Matches clues to entries in order (sequence alignment), so a missed or extra clue doesn't shift the
     * rest. A clue fits an entry well when its printed length equals the entry's length or its number's
     * last digit matches.
     */
    fun align(clues: List<RawClue>, entries: List<Entry>): List<Pair<RawClue, Entry>> {
        val m = clues.size
        val n = entries.size
        if (m == 0 || n == 0) return emptyList()
        fun fit(c: RawClue, e: Entry): Double {
            val len = printedLength(c.text)
            var s = when {
                len == null -> 0.5
                len == e.length -> 2.0
                else -> -0.5
            }
            val hint = c.numberHint
            if (hint != null) {
                if (hint == e.number) s += 1.5 else if (hint % 10 == e.number % 10) s += 1.0
            }
            return s
        }
        val gap = -1.0
        val score = Array(m + 1) { DoubleArray(n + 1) }
        for (i in 1..m) score[i][0] = i * gap
        for (j in 1..n) score[0][j] = j * gap
        for (i in 1..m) for (j in 1..n) {
            score[i][j] = maxOf(
                score[i - 1][j - 1] + fit(clues[i - 1], entries[j - 1]),
                score[i - 1][j] + gap,
                score[i][j - 1] + gap,
            )
        }
        val pairs = mutableListOf<Pair<RawClue, Entry>>()
        var i = m
        var j = n
        while (i > 0 && j > 0) {
            val diag = score[i - 1][j - 1] + fit(clues[i - 1], entries[j - 1])
            when {
                score[i][j] == diag -> { pairs += clues[i - 1] to entries[j - 1]; i--; j-- }
                score[i][j] == score[i - 1][j] + gap -> i--
                else -> j--
            }
        }
        return pairs.reversed()
    }
}

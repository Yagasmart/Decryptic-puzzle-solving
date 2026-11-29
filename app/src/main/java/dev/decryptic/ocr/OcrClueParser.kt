package dev.decryptic.ocr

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
    data class RawClue(val direction: Direction?, val numberHint: Int?, val text: String)

    private val NUMBERED = Regex("""^\s*(\d{1,2})\s*[.,]\s*""")
    private val BARE_NUMBER = Regex("""^\s*(\d{1,2})\s+(?=\D)""")
    private val LENGTH = Regex("""\(\s*\d[\d\s,\-–]*\)""")
    private val MARK = Regex("""\(\s*(?:\d[\d\s,\-–]*|[^\d()\s]{1,3})\s*\)""")

    /** Splits each column's text (in reading order) into clues. */
    fun parse(columns: List<String>): List<RawClue> {
        val out = mutableListOf<Builder>()
        var direction: Direction? = null
        var current: Builder? = null
        for (column in columns) {
            for (raw in column.lines()) {
                val line = raw.trim()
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
                    out += current
                } else if (current != null && !current.done) {
                    // A clue never continues after its length mark, so anything after it is not clue text.
                    val joinTight = current.text.endsWith("-") || current.text.endsWith("־")
                    current.text.append(if (joinTight) "" else " ").append(line)
                }
                if (current != null && LENGTH.containsMatchIn(current.text)) current.done = true
            }
        }
        return out.map { RawClue(it.direction, it.number, it.text.toString().trim()) }
    }

    private class Builder(val direction: Direction?, val number: Int?, val text: StringBuilder) {
        var done = false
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
    fun read(columns: List<String>, grid: Grid): List<Clue> {
        val raw = parse(columns)
        // Both headings must have been read; if one was misread, file all the clues in grid order instead
        // (all across clues come first, then the down ones), which the alignment handles just as well.
        val haveDirections = raw.any { it.direction == Direction.ACROSS } && raw.any { it.direction == Direction.DOWN }
        val pairs = if (haveDirections) {
            align(raw.filter { it.direction != Direction.DOWN }, grid.across) +
                align(raw.filter { it.direction == Direction.DOWN }, grid.down)
        } else {
            align(raw, grid.across + grid.down)
        }
        return pairs.map { (r, e) ->
            val (body, marks) = split(r.text)
            Clue(e.number, e.direction, body, marks)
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

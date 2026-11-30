package dev.decryptic.ocr

import dev.decryptic.Samples
import dev.decryptic.imaging.IntRect
import dev.decryptic.model.Area
import dev.decryptic.model.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OcrClueParserTest {

    /**
     * OCR-style text for the sample grid (made-up clues), with the flaws real OCR output has: the first digit
     * of two-digit numbers dropped, a bare number without its dot, a word split by a hyphen across lines, a
     * stray "0" starting a continuation line, junk before the first clue of a column and after the last.
     */
    private val right = """
        מאוזן:
        1. עיר הבירה של צרפת,
        בקיצור (5)
        4. שמש של בוקר (5)
        7. ספר עם הרבה דפים (5)
        8. ציפור קטנה ושרה (5)
        9 מכונה שעושה הכל
        לבד (מ)(7)
        1. כן באנגלית (2)
        4. רוח צד (2)
        5. מקום שבו גרים הרבה
        אנשים (4,3)
        8. פרי צהוב וחמוץ (5)
        9. צבע של שמיים בתל-
        אביב (5)
        0. מה ששומעים
        בקונצרט (ש)(5)
        1. יש לו ארבע רגליים או
        0 (מ)(5)
        מאונך:
        1. חסר לב (4)
        2. ינהגו איפה ואיפה (2,4)
        3. שער ישן (3)
    """.trimIndent()

    private val middle = """
        עוד תשבץ במוסף
        4. אחד מחמישה, מלמטה
        (7)
        5. כאן צריך להיות (4)
        6 מעט גשם ממרחק קצר (6,6)
        0. נתנו תמיכה (מ)(2,5)
    """.trimIndent()

    private val left = """
        2. ראו "6 מאונך"
        3. מודה על גשר (4,2)
        6. חולות החוף (4)
        7. גזירת שיער (4)
        89 . לא, אין ריקוד (ש)(3)
        בין הפותרים
        נכונה יוגרלו
    """.trimIndent()

    @Test
    fun `files every clue under the right number despite the dropped digits`() {
        val clues = OcrClueParser.read(listOf(right, middle, left), Samples.hebrewGrid)
        assertEquals(
            listOf(1, 4, 7, 8, 9, 11, 14, 15, 18, 19, 20, 21),
            clues.filter { it.direction == Direction.ACROSS }.map { it.number },
        )
        assertEquals(
            listOf(1, 2, 3, 4, 5, 6, 10, 12, 13, 16, 17, 19),
            clues.filter { it.direction == Direction.DOWN }.map { it.number },
        )
        fun clue(n: Int, d: Direction) = clues.single { it.number == n && it.direction == d }
        assertEquals("עיר הבירה של צרפת, בקיצור", clue(1, Direction.ACROSS).text)
        assertEquals("(5)", clue(1, Direction.ACROSS).enumeration)
        assertEquals("מכונה שעושה הכל לבד", clue(9, Direction.ACROSS).text)
        assertEquals("(מ) (7)", clue(9, Direction.ACROSS).enumeration)
        assertEquals("צבע של שמיים בתל-אביב", clue(19, Direction.ACROSS).text)
        assertEquals("יש לו ארבע רגליים או 0", clue(21, Direction.ACROSS).text)
        assertEquals("אחד מחמישה, מלמטה", clue(4, Direction.DOWN).text)
        assertEquals("ראו \"6 מאונך\"", clue(12, Direction.DOWN).text)
        // Junk after the last clue (a badge on the page) is not appended to it.
        assertEquals("לא, אין ריקוד", clue(19, Direction.DOWN).text)
    }

    @Test
    fun `a missing clue doesn't shift the ones after it`() {
        val withoutFour = right.lines().filterNot { it.contains("שמש של בוקר") }.joinToString("\n")
        val clues = OcrClueParser.read(listOf(withoutFour, middle, left), Samples.hebrewGrid)
        val across = clues.filter { it.direction == Direction.ACROSS }
        assertNull(across.firstOrNull { it.number == 4 })
        assertEquals("ספר עם הרבה דפים", across.single { it.number == 7 }.text)
        assertEquals("רוח צד", across.single { it.number == 14 }.text)
    }

    @Test
    fun `notes where each clue is printed, one box per column`() {
        // Three columns on a 1000 × 2000 page (right x 700–1000, middle 350–650, left 0–300), lines 40 px apart.
        fun place(lines: List<String>, left: Int) = lines.mapIndexed { i, line ->
            OcrClueParser.OcrLine(line, IntRect(left, 100 + i * 40, left + 300, 130 + i * 40))
        }
        // 10 down starts at the foot of the middle column and ends at the head of the left one.
        val middleOpen = middle.lines().dropLast(1) + "0. נתנו תמיכה"
        val leftCont = listOf("(מ)(2,5)") + left.lines()
        val clues = OcrClueParser.readLines(
            listOf(place(right.lines(), 700), place(middleOpen, 350), place(leftCont, 0)),
            Samples.hebrewGrid, 1000, 2000,
        )
        fun clue(n: Int, d: Direction) = clues.single { it.number == n && it.direction == d }

        // 1 across: the second and third lines of the right column.
        assertEquals(listOf(Area(0.7f, 140 / 2000f, 1f, 210 / 2000f)), clue(1, Direction.ACROSS).areas)
        val ten = clue(10, Direction.DOWN)
        assertEquals("נתנו תמיכה", ten.text)
        assertEquals("(מ) (2,5)", ten.enumeration)
        assertEquals(
            listOf(Area(0.35f, 300 / 2000f, 0.65f, 330 / 2000f), Area(0f, 100 / 2000f, 0.3f, 130 / 2000f)),
            ten.areas,
        )
        // Plain text (no positions): no areas.
        assertEquals(emptyList<Area>(), OcrClueParser.read(listOf(right, middle, left), Samples.hebrewGrid).first().areas)
    }

    @Test
    fun `printed lengths`() {
        assertEquals(7, OcrClueParser.printedLength("זוחל עברי (מ)(4,3)"))
        assertEquals(5, OcrClueParser.printedLength("(ש) (5)"))
        assertNull(OcrClueParser.printedLength("ראו \"6 מאונך\""))
        assertEquals("מצבי מתח ל־20" to "(5)", OcrClueParser.split("מצבי מתח ל*20 (5)"))
    }
}

package dev.decryptic.claude

import dev.decryptic.Samples
import dev.decryptic.model.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClueReaderTest {

    @Test
    fun `parses clues, title and notes`() {
        val raw = """
            {"title":"תרתי משמע","clues":[
              {"number":4,"direction":"down","text":"אחד מחמישה, מלמטה","enumeration":"(7)"},
              {"number":1,"direction":"across","text":"עיר הבירה של צרפת, בקיצור","enumeration":"(5)"},
              {"number":1,"direction":"across","text":"duplicate","enumeration":""},
              {"number":9,"direction":"sideways","text":"bad direction","enumeration":""}
            ],"notes":"16 מאונך חתוך"}
        """.trimIndent()
        val r = ClueReader.parse(raw) as ClueReadResult.Success
        assertEquals("תרתי משמע", r.title)
        assertEquals("16 מאונך חתוך", r.notes)
        assertEquals(listOf(1 to Direction.ACROSS, 4 to Direction.DOWN), r.clues.map { it.number to it.direction })
        assertEquals("(7)", r.clues[1].enumeration)
    }

    @Test
    fun `moves a trailing length mark out of the clue text`() {
        val raw = """{"title":"","clues":[{"number":2,"direction":"down","text":"ינהגו איפה ואיפה (2,4) (מ)","enumeration":""}],"notes":""}"""
        val c = (ClueReader.parse(raw) as ClueReadResult.Success).clues.single()
        assertEquals("ינהגו איפה ואיפה", c.text)
        assertEquals("(2,4) (מ)", c.enumeration)
    }

    @Test
    fun `text around the JSON is ignored, garbage is reported`() {
        assertTrue(ClueReader.parse("Here you go: {\"title\":\"\",\"clues\":[],\"notes\":\"\"} done") is ClueReadResult.Success)
        assertTrue(ClueReader.parse("no json at all") is ClueReadResult.Failure)
    }

    @Test
    fun `entry list tells Claude every slot`() {
        val text = ClueReader.entryList(Samples.hebrewGrid)
        assertTrue(text, text.contains("Across: 1 (5), 4 (5), 7 (5), 8 (5), 9 (7), 11 (2)"))
        assertTrue(text, text.contains("Down: 1 (4), 2 (6), 3 (3), 4 (7)"))
    }

    @Test
    fun `request carries model, images, schema and fallback`() {
        val params = ClueReader("test-key").buildParams(byteArrayOf(1, 2, 3), byteArrayOf(4, 5), Samples.hebrewGrid)
        assertEquals(ClueReader.MODEL, params.model().asString())
        assertEquals(16000L, params.maxTokens())
        val content = params.messages().single().content().asContentBlockParams()
        assertEquals(2, content.count { it.isImage() })
        assertEquals(3, content.count { it.isText() })
        assertTrue(params.outputConfig().isPresent)
        assertEquals("server-side-fallback-2026-07-01", params._headers().values("anthropic-beta").single())
        assertTrue(params._additionalBodyProperties().containsKey("fallbacks"))
    }
}

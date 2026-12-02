package dev.markdownbar

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingStateTest {
    @Test
    fun `width presets map to exact css`() {
        assertEquals("160mm", ReadingState(widthMode = "a4").maxWidthCss())
        assertEquals("66ch", ReadingState(widthMode = "narrow").maxWidthCss())
        assertEquals("80ch", ReadingState(widthMode = "medium").maxWidthCss())
        assertEquals("100ch", ReadingState(widthMode = "wide").maxWidthCss())
        assertNull(ReadingState(widthMode = "full").maxWidthCss())
        assertEquals("120ch", ReadingState(widthMode = "custom", customChars = 120).maxWidthCss())
    }

    @Test
    fun `normalized clamps and repairs`() {
        val s = ReadingState("bogus", 5, 99, "  Georgia  ").normalized()
        assertEquals(ReadingState("medium", 40, 32, "Georgia"), s)
        assertEquals(200, ReadingState(customChars = 9999).normalized().customChars)
        assertEquals(8, ReadingState(fontSize = 3).normalized().fontSize)
        assertEquals(0, ReadingState(fontSize = 0).normalized().fontSize) // default stays default
        assertEquals(0, ReadingState(fontSize = -4).normalized().fontSize)
    }

    @Test
    fun `font family with css-breaking characters is dropped`() {
        for (bad in listOf("a\"b", "a'b", "a\\b", "a;b", "a}b", "a{b", "a<b", "x".repeat(300), "a\nb")) {
            assertEquals(bad, "", ReadingState(fontFamily = bad).normalized().fontFamily)
        }
        assertEquals("JetBrains Mono", ReadingState(fontFamily = "JetBrains Mono").normalized().fontFamily)
    }

    @Test
    fun `json round trip`() {
        val s = ReadingState("custom", 120, 16, "Georgia")
        assertEquals(s, ReadingState.fromJson(s.toJson(listOf("Arial", "Georgia"))))
        val parsed = JsonParser.parseString(s.toJson(listOf("Arial"))).asJsonObject
        assertEquals("120ch", parsed["maxWidth"].asString)
        assertEquals("Arial", parsed["fonts"].asJsonArray[0].asString)
        assertTrue(JsonParser.parseString(ReadingState("full").toJson(emptyList())).asJsonObject["maxWidth"].isJsonNull)
    }

    @Test
    fun `fromJson tolerates garbage`() {
        assertNull(ReadingState.fromJson("not json"))
        assertNull(ReadingState.fromJson("[1,2]"))
        assertNull(ReadingState.fromJson(""))
        assertEquals(ReadingState(), ReadingState.fromJson("{}"))
        assertEquals(
            ReadingState(),
            ReadingState.fromJson("""{"widthMode":7,"customChars":"x","fontSize":null,"fontFamily":{}}"""),
        )
        assertEquals(200, ReadingState.fromJson("""{"widthMode":"custom","customChars":1e9}""")!!.customChars)
    }

    // A partial or mistyped message must not wipe the reader's other choices.
    @Test
    fun `fromJson keeps the base for missing or mistyped fields`() {
        val base = ReadingState("a4", 120, 18, "Georgia")
        assertEquals(base, ReadingState.fromJson("{}", base))
        assertEquals(base.copy(fontSize = 20), ReadingState.fromJson("""{"fontSize":20,"widthMode":7}""", base))
        assertEquals(base.copy(fontFamily = ""), ReadingState.fromJson("""{"fontFamily":""}""", base))
    }
}

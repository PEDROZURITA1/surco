package com.pedro.surco.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsParserTest {

    @Test
    fun parsesSyncedLrcWithOffsetAndMultipleTags() {
        val lrc = """
            [ar:Marea Baja]
            [ti:Prueba]
            [offset:500]
            [00:01.00]<00:01.00>Primera línea
            [00:03.50][00:08.00]Estribillo
            [00:05.00]Segunda línea
        """.trimIndent()

        val parsed = LyricsParser.parse(lrc)
        assertTrue(parsed.synced)
        assertEquals(4, parsed.lines.size)
        // Sorted by timeMs after subtracting offset=500ms
        assertEquals(500L, parsed.lines[0].timeMs)
        assertEquals("Primera línea", parsed.lines[0].text)
        assertEquals(3000L, parsed.lines[1].timeMs)
        assertEquals("Estribillo", parsed.lines[1].text)
        assertEquals(4500L, parsed.lines[2].timeMs)
        assertEquals("Segunda línea", parsed.lines[2].text)
        assertEquals(7500L, parsed.lines[3].timeMs)
        assertEquals("Estribillo", parsed.lines[3].text)

        assertEquals(-1, parsed.currentLineIndex(100L))
        assertEquals(0, parsed.currentLineIndex(500L))
        assertEquals(1, parsed.currentLineIndex(3200L))
        assertEquals(3, parsed.currentLineIndex(99_000L))
    }

    @Test
    fun parsesPlainLyricsWhenNoTimestamps() {
        val parsed = LyricsParser.parse("Verso uno\n\nVerso dos")
        assertFalse(parsed.synced)
        assertTrue(parsed.lines.isEmpty())
        assertEquals("Verso uno\n\nVerso dos", parsed.plain)
    }

    @Test
    fun handlesBlankOrNullInput() {
        assertTrue(LyricsParser.parse(null).isEmpty)
        assertTrue(LyricsParser.parse("   \n  ").isEmpty)
    }
}

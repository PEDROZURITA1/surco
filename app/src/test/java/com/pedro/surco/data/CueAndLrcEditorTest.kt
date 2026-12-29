package com.pedro.surco.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CueAndLrcEditorTest {

    // ---------------------------------------------------------------------
    // Hojas CUE
    // ---------------------------------------------------------------------

    @Test
    fun cueParserReadsAlbumMetadataAndTrackIndexes() {
        val cue = """
            REM GENRE "Jazz"
            REM DATE 2021
            REM COMMENT "Edición especial"
            PERFORMER "Marea Baja"
            TITLE "Nocturno en Cobre"
            FILE "Nocturno en Cobre.flac" WAVE
              TRACK 01 AUDIO
                TITLE "Luces de neón"
                PERFORMER "Marea Baja"
                INDEX 00 00:00:00
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Madrugada en la ría (remaster)"
                INDEX 01 03:42:30
              TRACK 03 AUDIO
                TITLE "Cierre"
                INDEX 01 07:15:00
        """.trimIndent()

        val sheet = CueParser.parse(cue)!!
        assertEquals("Nocturno en Cobre", sheet.title)
        assertEquals("Marea Baja", sheet.performer)
        assertEquals("Jazz", sheet.genre)
        assertEquals("2021", sheet.date)
        assertEquals("Edición especial", sheet.comment)
        assertEquals(3, sheet.tracks.size)

        val first = sheet.tracks[0]
        assertEquals(1, first.number)
        assertEquals("Luces de neón", first.title)
        assertEquals("Marea Baja", first.performer)
        assertEquals(0L, first.startMs)
        assertEquals("Nocturno en Cobre.flac", first.file)

        val second = sheet.tracks[1]
        assertEquals(2, second.number)
        assertEquals("Madrugada en la ría (remaster)", second.title)
        assertNull(second.performer)
        assertEquals(222_400L, second.startMs)
        assertEquals("Nocturno en Cobre.flac", second.file)

        val third = sheet.tracks[2]
        assertEquals(3, third.number)
        assertEquals("Cierre", third.title)
        assertEquals(435_000L, third.startMs)
        assertEquals("Nocturno en Cobre.flac", third.file)
    }

    @Test
    fun cueParserHandlesUnquotedFileAndSkipsTracksWithoutIndex() {
        val cue = """
            TITLE Nocturno
            FILE album.flac WAVE
            TRACK 01 AUDIO
              TITLE "Uno"
              INDEX 01 00:00:00
            TRACK 02 AUDIO
              TITLE "Sin índice"
            TRACK 03 AUDIO
              TITLE "Dos"
              INDEX 01 01:30.50
        """.trimIndent()

        val sheet = CueParser.parse(cue)!!
        assertEquals("Nocturno", sheet.title)
        assertNull(sheet.performer)
        assertNull(sheet.genre)
        assertEquals(2, sheet.tracks.size)
        assertEquals(listOf(1, 3), sheet.tracks.map { it.number })
        assertEquals("Uno", sheet.tracks[0].title)
        assertEquals(0L, sheet.tracks[0].startMs)
        assertEquals("Dos", sheet.tracks[1].title)
        assertEquals(90_666L, sheet.tracks[1].startMs)
        assertEquals("album.flac", sheet.tracks[0].file)
        assertEquals("album.flac", sheet.tracks[1].file)

        assertNull(CueParser.parse("REM GENRE Jazz\nTITLE Nada"))
        assertNull(CueParser.parse("   "))
    }

    @Test
    fun cueParseTimeUsesSeventyFiveFramesPerSecond() {
        assertEquals(0L, CueParser.parseTime("00:00:00"))
        assertEquals(222_400L, CueParser.parseTime("03:42:30"))
        assertEquals(62_040L, CueParser.parseTime("01:02:03"))
        assertEquals(62_666L, CueParser.parseTime("1:02.50"))
        assertEquals(6_000_000L, CueParser.parseTime("100:00:00"))
        assertEquals(59_986L, CueParser.parseTime(" 00:59:74 "))

        // Segundos o fotogramas fuera de rango no se aceptan.
        assertNull(CueParser.parseTime("00:60:00"))
        assertNull(CueParser.parseTime("00:00:75"))
        assertNull(CueParser.parseTime("00:10"))
        assertNull(CueParser.parseTime("abc"))
    }

    @Test
    fun cueTracksAreReadOnlyAndOnlyFlacCanEditTags() {
        val cueTrack = Track(format = "FLAC", clipStartMs = 0L, clipEndMs = 60_000L, cueSheet = "/m/album.cue")
        assertTrue(cueTrack.isCueTrack)
        assertFalse(cueTrack.canEditTags)

        val flac = Track(format = "FLAC")
        assertFalse(flac.isCueTrack)
        assertTrue(flac.canEditTags)
        assertTrue(Track(format = "flac").canEditTags)
        assertFalse(Track(format = "MP3").canEditTags)
        assertFalse(Track(format = "MP3", clipStartMs = 0L).canEditTags)
    }

    // ---------------------------------------------------------------------
    // Letras con tiempos por palabra y editor LRC
    // ---------------------------------------------------------------------

    @Test
    fun wordTimedLyricsExposeWordsAndHighlightSegments() {
        val lrc = "[00:10.00]<00:10.00>Hola <00:10.50>mundo <00:11.00>cruel\n[00:12.00] Línea normal"
        val parsed = LyricsParser.parse(lrc)
        assertTrue(parsed.synced)
        assertTrue(parsed.hasWordTiming)
        assertEquals(2, parsed.lines.size)

        val first = parsed.lines[0]
        assertEquals(10_000L, first.timeMs)
        assertEquals("Hola mundo cruel", first.text)
        assertTrue(first.hasWordTiming)
        assertEquals(3, first.words.size)
        assertEquals("Hola ", first.words[0].text)
        assertEquals(10_000L, first.words[0].timeMs)
        assertEquals("mundo ", first.words[1].text)
        assertEquals(10_500L, first.words[1].timeMs)
        assertEquals("cruel", first.words[2].text)
        assertEquals(11_000L, first.words[2].timeMs)

        val second = parsed.lines[1]
        assertEquals(12_000L, second.timeMs)
        assertEquals("Línea normal", second.text)
        assertFalse(second.hasWordTiming)

        assertEquals(
            listOf("Hola " to false, "mundo " to false, "cruel" to false),
            lyricHighlightSegments(first, 9_999L),
        )
        assertEquals(
            listOf("Hola " to true, "mundo " to true, "cruel" to false),
            lyricHighlightSegments(first, 10_500L),
        )
        assertEquals(
            listOf("Hola " to true, "mundo " to true, "cruel" to true),
            lyricHighlightSegments(first, 11_000L),
        )
        // Una línea sin tiempos por palabra se resalta entera.
        assertEquals(listOf("Línea normal" to true), lyricHighlightSegments(second, 0L))
    }

    @Test
    fun offsetShiftsWordTimesAndPlainAndLrcViewsMatch() {
        val parsed = LyricsParser.parse("[offset:500]\n[00:01.00]<00:01.00>Uno <00:01.20>dos\n[00:00.20]Antes")
        assertEquals(2, parsed.lines.size)
        assertEquals("Antes", parsed.lines[0].text)
        assertEquals(0L, parsed.lines[0].timeMs)
        assertEquals("Uno dos", parsed.lines[1].text)
        assertEquals(500L, parsed.lines[1].timeMs)
        assertEquals(listOf(500L, 700L), parsed.lines[1].words.map { it.timeMs })
        assertEquals(listOf("Uno ", "dos"), parsed.lines[1].words.map { it.text })

        val simple = LyricsParser.parse("[00:10.00]<00:10.00>Hola <00:10.50>mundo <00:11.00>cruel\n[00:12.00] Línea normal")
        assertEquals("Hola mundo cruel\nLínea normal", simple.plainText())
        assertEquals("[00:10.00] Hola mundo cruel\n[00:12.00] Línea normal", simple.toLrcText())

        val plain = LyricsParser.parse("Verso uno\n\nVerso dos")
        assertFalse(plain.hasWordTiming)
        assertEquals("Verso uno\n\nVerso dos", plain.plainText())
        assertEquals("Verso uno\n\nVerso dos", plain.toLrcText())
    }

    @Test
    fun formatTimestampAndStampAtCursorAdvanceLineByLine() {
        assertEquals("[00:00.00]", LrcEditor.formatTimestamp(0L))
        assertEquals("[00:00.00]", LrcEditor.formatTimestamp(-50L))
        assertEquals("[00:01.23]", LrcEditor.formatTimestamp(1_234L))
        assertEquals("[00:01.99]", LrcEditor.formatTimestamp(1_999L))
        assertEquals("[01:01.23]", LrcEditor.formatTimestamp(61_230L))
        assertEquals("[59:59.99]", LrcEditor.formatTimestamp(3_599_999L))
        assertEquals("[60:00.00]", LrcEditor.formatTimestamp(3_600_000L))

        val original = "Primera línea\nSegunda línea\nTercera línea"
        val first = LrcEditor.stampAtCursor(original, 0, 12_340L)
        assertTrue(first.changed)
        assertEquals("[00:12.34] Primera línea\nSegunda línea\nTercera línea", first.text)
        assertEquals(25, first.cursor)
        assertEquals("Segunda línea", first.text.substring(first.cursor).substringBefore('\n'))

        val second = LrcEditor.stampAtCursor(first.text, first.cursor, 60_000L)
        assertTrue(second.changed)
        assertEquals(
            "[00:12.34] Primera línea\n[01:00.00] Segunda línea\nTercera línea",
            second.text,
        )
        assertEquals("Tercera línea", second.text.substring(second.cursor).substringBefore('\n'))

        // Volver a estampar una línea sustituye la marca anterior, venga el cursor de donde venga.
        val restamped = LrcEditor.stampAtCursor("[00:01.00] Hola\nMundo", 5, 5_000L)
        assertEquals("[00:05.00] Hola\nMundo", restamped.text)
        assertEquals(16, restamped.cursor)

        // Última línea sin salto final: el cursor queda al final del texto.
        val last = LrcEditor.stampAtCursor("Hola", 4, 1_000L)
        assertEquals("[00:01.00] Hola", last.text)
        assertEquals(last.text.length, last.cursor)

        // Línea en blanco: no se toca nada y el cursor se limita al texto.
        val blank = LrcEditor.stampAtCursor("Uno\n   \nDos", 5, 2_000L)
        assertFalse(blank.changed)
        assertEquals("Uno\n   \nDos", blank.text)
        assertEquals(5, blank.cursor)
        val clamped = LrcEditor.stampAtCursor("Uno", 99, 2_000L)
        assertEquals("[00:02.00] Uno", clamped.text)
        assertEquals(14, clamped.cursor)
        assertEquals("[00:02.00] Uno", LrcEditor.stampAtCursor("Uno", -5, 2_000L).text)
    }

    @Test
    fun clearTimestampsStripsLineAndWordTags() {
        val marked = "[00:01.00] Hola <00:01.50>mundo\n[00:03.00][00:05.00] Otra\n\nSin marca"
        assertEquals("Hola mundo\nOtra\n\nSin marca", LrcEditor.clearTimestamps(marked))

        // Texto ya limpio se puede volver a marcar desde cero.
        val clean = LrcEditor.clearTimestamps(marked)
        val stamped = LrcEditor.stampAtCursor(clean, 0, 1_000L)
        assertEquals("[00:01.00] Hola mundo\nOtra\n\nSin marca", stamped.text)
    }

    @Test
    fun cueTrackLyricsAreWindowedAndShiftedToTrackStart() {
        val parsed = LyricsParser.parse(
            "[00:00.50]Uno\n" +
                "[00:03.00]<00:03.00>Dos <00:03.50>palabras\n" +
                "[00:07.00]Tres\n" +
                "[00:12.00]<00:12.00>Cuatro <00:12.50>eco\n" +
                "[00:25.00]Cinco\n",
        )
        val first = LyricsLoader.windowLyrics(parsed, 0L, 10_000L)
        assertEquals(listOf("Uno", "Dos palabras", "Tres"), first.lines.map { it.text })
        assertEquals(listOf(500L, 3000L, 7000L), first.lines.map { it.timeMs })

        val second = LyricsLoader.windowLyrics(parsed, 10_000L, 20_000L)
        val line = second.lines.single()
        assertEquals("Cuatro eco", line.text)
        assertEquals(2000L, line.timeMs)
        assertEquals(listOf(2000L, 2500L), line.words.map { it.timeMs })

        val third = LyricsLoader.windowLyrics(parsed, 20_000L, null)
        assertEquals("Cinco", third.lines.single().text)
        assertEquals(5000L, third.lines.single().timeMs)

        // Ventana sin líneas: letra vacía y sin marcas.
        val empty = LyricsLoader.windowLyrics(parsed, 30_000L, 40_000L)
        assertTrue(empty.isEmpty)
        assertFalse(empty.synced)

        // La letra sin tiempos solo se asigna a la primera pista (la que empieza en 0).
        val plain = LyricsParser.parse("Solo texto\nOtra línea")
        assertEquals(plain, LyricsLoader.windowLyrics(plain, 0L, 10_000L))
        assertTrue(LyricsLoader.windowLyrics(plain, 10_000L, 20_000L).isEmpty)
    }

    @Test
    fun cueTrackLoadsOnlyItsSliceOfTheSharedSidecar() {
        val dir = File(System.getProperty("java.io.tmpdir"), "surco-cue-lrc-test-${System.nanoTime()}")
        assertTrue(dir.mkdirs())
        try {
            val audio = File(dir, "Concierto.wav").apply { writeBytes(ByteArray(16)) }
            File(dir, "Concierto.lrc").writeText(
                "[00:01.00]Intro\n[00:11.00]Segunda parte\n[00:21.00]Final\n",
                Charsets.UTF_8,
            )
            fun cueTrack(id: String, start: Long, end: Long) = Track(
                id = id,
                path = audio.absolutePath,
                title = id,
                format = "WAV",
                clipStartMs = start,
                clipEndMs = end,
                cueSheet = File(dir, "Concierto.cue").absolutePath,
            )

            val first = cueTrack("Pista 1", 0L, 10_000L)
            val second = cueTrack("Pista 2", 10_000L, 20_000L)
            val third = cueTrack("Pista 3", 30_000L, 40_000L)

            assertTrue(LyricsLoader.hasAnyLyrics(first))
            assertEquals("Intro", LyricsLoader.load(first).lines.single().text)
            assertEquals(1000L, LyricsLoader.load(first).lines.single().timeMs)

            assertTrue(LyricsLoader.hasAnyLyrics(second))
            val loadedSecond = LyricsLoader.load(second)
            assertEquals("Segunda parte", loadedSecond.lines.single().text)
            assertEquals(1000L, loadedSecond.lines.single().timeMs)

            // La tercera pista no tiene líneas en su ventana aunque el .lrc exista.
            assertFalse(LyricsLoader.hasAnyLyrics(third))
            assertTrue(LyricsLoader.load(third).isEmpty)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun lyricsLoaderPrefersSidecarAndFallsBackToEmbedded() {
        val dir = File(System.getProperty("java.io.tmpdir"), "surco-lrc-test-${System.nanoTime()}")
        assertTrue(dir.mkdirs())
        try {
            val audio = File(dir, "Tema.flac").apply { writeBytes(ByteArray(16)) }
            val sidecar = File(dir, "Tema.lrc")
            val track = Track(
                id = "t",
                path = audio.absolutePath,
                title = "Tema",
                embeddedLyrics = "[00:09.00] Letra incrustada",
            )

            assertTrue(LyricsLoader.hasAnyLyrics(track))
            assertEquals("Letra incrustada", LyricsLoader.load(track).lines.single().text)
            assertEquals("[00:09.00] Letra incrustada", LyricsLoader.editableText(track))

            // Un .lrc con solo espacios no tapa la letra incrustada.
            sidecar.writeText("   \n")
            assertEquals("Letra incrustada", LyricsLoader.load(track).lines.single().text)

            // Al guardar desde el editor se crea el .lrc y pasa a mandar el archivo.
            assertTrue(LyricsLoader.saveSidecar(track, "  [00:01.00] Desde el editor  "))
            assertTrue(sidecar.isFile)
            assertEquals("[00:01.00] Desde el editor\n", sidecar.readText(Charsets.UTF_8))
            assertEquals("[00:01.00] Desde el editor", LyricsLoader.editableText(track))
            val loaded = LyricsLoader.load(track)
            assertTrue(loaded.synced)
            assertEquals("Desde el editor", loaded.lines.single().text)
            assertEquals(1_000L, loaded.lines.single().timeMs)

            // Sin .lrc ni letra incrustada no hay nada que mostrar ni que guardar en ruta vacía.
            sidecar.delete()
            val plain = track.copy(embeddedLyrics = null)
            assertFalse(LyricsLoader.hasAnyLyrics(plain))
            assertTrue(LyricsLoader.load(plain).isEmpty)
            assertEquals("", LyricsLoader.editableText(plain))
            assertFalse(LyricsLoader.saveSidecar(plain.copy(path = ""), "x"))
        } finally {
            dir.deleteRecursively()
        }
    }
}

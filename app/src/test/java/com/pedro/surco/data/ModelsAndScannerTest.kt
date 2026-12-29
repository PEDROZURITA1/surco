package com.pedro.surco.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsAndScannerTest {

    @Test
    fun isHiResChecksBitDepthAndSampleRate() {
        assertFalse(Track(bitsPerSample = 16, sampleRateHz = 44100).isHiRes)
        assertFalse(Track(bitsPerSample = 16, sampleRateHz = 48000).isHiRes)
        assertTrue(Track(bitsPerSample = 24, sampleRateHz = 44100).isHiRes)
        assertTrue(Track(bitsPerSample = 16, sampleRateHz = 96000).isHiRes)
        assertTrue(Track(bitsPerSample = 24, sampleRateHz = 192000).isHiRes)
    }

    @Test
    fun formattersProduceExpectedSpanishStrings() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("3:45", formatDuration(225_000L))
        assertEquals("1:02:03", formatDuration(3_723_000L))
        assertEquals("0 min", formatTotalDuration(0L))
        assertEquals("41 s", formatTotalDuration(41_000L))
        assertEquals("15 min", formatTotalDuration(15 * 60_000L))
        assertEquals("2 h", formatTotalDuration(120 * 60_000L))
        assertEquals("1 h 5 min", formatTotalDuration(65 * 60_000L))
        assertEquals("512 B", formatBytes(512))
        assertEquals("2 KB", formatBytes(2048))
    }

    @Test
    fun normalizeForSearchStripsAccentsAndCase() {
        assertEquals("oxido y miel", normalizeForSearch("  Óxido y Míel  "))
        assertEquals("cancion", normalizeForSearch("CANCIÓN"))
    }

    @Test
    fun downloadHelpersSanitizeNamesAndEncodeRelativePaths() {
        assertEquals("audio.flac", DownloadRepository.sanitizeFileName(".flac", "flac"))
        assertEquals("audio.flac", DownloadRepository.sanitizeFileName("...flac", "flac"))
        assertEquals("audio.mp3", DownloadRepository.sanitizeFileName("   ", "mp3"))
        assertEquals("_CON.flac", DownloadRepository.sanitizeFileName("CON.flac", "flac"))
        assertEquals("a_b.flac", DownloadRepository.sanitizeFileName("a:b.flac", "flac"))
        assertEquals("a+b.flac", DownloadRepository.sanitizeFileName("a+b.flac", "flac"))
        assertEquals("mi archivo.flac", DownloadRepository.sanitizeFileName("mi archivo.flac", "flac"))
        assertEquals("tema (1).flac", DownloadRepository.sanitizeFileName("tema (1).flac", "flac"))

        assertEquals("sub/mi%20archivo.flac", DownloadRepository.encodeRelativePath("sub/mi archivo.flac"))
        assertEquals("sub/Canci%C3%B3n.flac", DownloadRepository.encodeRelativePath("sub/Canción.flac"))
        assertEquals("sub/ya%20codificado.flac", DownloadRepository.encodeRelativePath("sub/ya%20codificado.flac"))
        assertEquals("uno+dos.flac", DownloadRepository.encodeRelativePath("uno+dos.flac"))

        assertEquals("mi archivo.flac", DownloadRepository.decodePathSegment("mi%20archivo.flac"))
        assertEquals("Canción ñ.flac", DownloadRepository.decodePathSegment("Canci%C3%B3n%20%C3%B1.flac"))
        assertEquals("mas+nombre.flac", DownloadRepository.decodePathSegment("mas+nombre.flac"))
        assertEquals("cien%nombre.flac", DownloadRepository.decodePathSegment("cien%nombre.flac"))
        assertEquals("100%.flac", DownloadRepository.decodePathSegment("100%.flac"))
        assertEquals("tema%2", DownloadRepository.decodePathSegment("tema%2"))
    }

    @Test
    fun scannerParsesTrackNumbersAndYears() {
        assertEquals(3 to 12, LibraryScanner.parseNumberPair("3/12"))
        assertEquals(7 to null, LibraryScanner.parseNumberPair("07"))
        assertEquals(null to null, LibraryScanner.parseNumberPair("abc"))
        assertEquals(2024, LibraryScanner.parseYear("2024-05-12"))
        assertEquals(null, LibraryScanner.parseYear("99"))
    }
}

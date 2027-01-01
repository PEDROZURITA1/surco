package com.pedro.surco.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadNameSanitizeTest {

    @Test
    fun stripsBidiAndFormatControls() {
        // U+202E (RTL override) puede voltear el nombre para que parezca otra extensión.
        val dirty = "canción\u202Ecalp\u202E.flac"
        val clean = DownloadRepository.sanitizeFileName(dirty, "flac")
        assertEquals("canción_calp_.flac", clean)
        assertFalse(clean.any { it.code in 0x202A..0x202E })

        val zeroWidth = "te\u200Bma\uFEFF.flac"
        assertEquals("te_ma_.flac", DownloadRepository.sanitizeFileName(zeroWidth, "flac"))
    }

    @Test
    fun normalizesToNfc() {
        // «ó» descompuesta (o + acento combinante) pasa a un solo code point.
        val decomposed = "Cancio\u0301n.flac"
        val clean = DownloadRepository.sanitizeFileName(decomposed, "flac")
        assertEquals("Canción.flac", clean)
        assertTrue(clean.contains('\u00F3'))
        assertFalse(clean.contains('\u0301'))
    }

    @Test
    fun byteTruncationNeverSplitsCodePoints() {
        val long = "á".repeat(200)
        val cut = DownloadRepository.truncateToUtf8Bytes(long, 180)
        // «á» ocupa 2 bytes: caben 90 exactos.
        assertEquals(180, cut.toByteArray(Charsets.UTF_8).size)
        assertEquals(90, cut.length)

        val emoji = "a".repeat(179) + "🎵" + "b".repeat(20)
        val cutEmoji = DownloadRepository.truncateToUtf8Bytes(emoji, 180)
        assertEquals(179, cutEmoji.length)
        assertTrue("cabe justo sin el emoji", !cutEmoji.contains("🎵"))
    }

    @Test
    fun longMultibyteNameStaysWithinComponentLimit() {
        val raw = "áéíóú".repeat(60) + ".flac"
        val clean = DownloadRepository.sanitizeFileName(raw, "flac")
        // Sin el recorte de bytes el nombre pasaría de 255 bytes en UTF-8.
        assertTrue(clean.toByteArray(Charsets.UTF_8).size > 255)
        val base = clean.substringBeforeLast('.')
        val fits = DownloadRepository.truncateToUtf8Bytes(base, 180).trimEnd('.', ' ', '_') + ".flac"
        assertTrue(fits.toByteArray(Charsets.UTF_8).size <= 200)
    }

    @Test
    fun httpsToHttpRedirectIsDowngrade() {
        assertFalse(DownloadRepository.isRedirectAllowed("https", "http"))
        assertFalse(DownloadRepository.isRedirectAllowed("HTTPS", "Http"))
        assertTrue(DownloadRepository.isRedirectAllowed("https", "https"))
        assertTrue(DownloadRepository.isRedirectAllowed("http", "https"))
        assertTrue(DownloadRepository.isRedirectAllowed("http", "http"))
    }

    @Test
    fun localHttpDetection() {
        assertTrue(DownloadRepository.isLocalHttpUrl("http://192.168.1.20:8000/tema.flac"))
        assertTrue(DownloadRepository.isLocalHttpUrl("http://10.0.2.2:8765/tema.flac"))
        assertTrue(DownloadRepository.isLocalHttpUrl("http://172.16.0.5/tema.flac"))
        assertTrue(DownloadRepository.isLocalHttpUrl("http://localhost:8000/tema.flac"))
        assertTrue(DownloadRepository.isLocalHttpUrl("http://127.0.0.1/tema.flac"))
        assertFalse(DownloadRepository.isLocalHttpUrl("http://172.32.0.5/tema.flac"))
        assertFalse(DownloadRepository.isLocalHttpUrl("http://ejemplo.com/tema.flac"))
        assertFalse(DownloadRepository.isLocalHttpUrl("https://192.168.1.20/tema.flac"))
        assertFalse(DownloadRepository.isLocalHttpUrl("no es una url"))
    }
}

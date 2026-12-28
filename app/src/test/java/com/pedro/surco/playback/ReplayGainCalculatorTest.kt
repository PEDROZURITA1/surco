package com.pedro.surco.playback

import com.pedro.surco.data.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayGainCalculatorTest {

    private val tagged = Track(
        id = "t1",
        title = "Con etiquetas",
        replayGainTrackDb = -6.5f,
        replayGainAlbumDb = -8.0f,
        replayGainTrackPeak = 0.95f,
        replayGainAlbumPeak = 0.98f,
    )

    @Test
    fun parsesGainAndPeakTags() {
        assertEquals(-6.5f, ReplayGainCalculator.gainFromTag("-6.50 dB")!!, 1e-4f)
        assertEquals(3.2f, ReplayGainCalculator.gainFromTag("ReplayGain: +3,2 dB")!!, 1e-4f)
        assertNull(ReplayGainCalculator.gainFromTag(""))
        assertNull(ReplayGainCalculator.gainFromTag(null))
        assertNull(ReplayGainCalculator.gainFromTag("sin números"))
        assertEquals(0.98f, ReplayGainCalculator.peakFromTag(" 0.98 ")!!, 1e-4f)
        assertEquals(1.0f, ReplayGainCalculator.peakFromTag("1,0")!!, 1e-4f)
        assertNull(ReplayGainCalculator.peakFromTag("0"))
        assertNull(ReplayGainCalculator.peakFromTag(">=1.00"))
    }

    @Test
    fun offModeOrMissingTrackProducesNoGain() {
        assertNull(ReplayGainCalculator.compute(tagged, ReplayGainSettings(mode = ReplayGainMode.OFF)))
        assertNull(ReplayGainCalculator.compute(null, ReplayGainSettings(mode = ReplayGainMode.TRACK)))
    }

    @Test
    fun trackModeAddsPreampToTrackTag() {
        val applied = ReplayGainCalculator.compute(
            tagged,
            ReplayGainSettings(mode = ReplayGainMode.TRACK, preampDb = 2f, preventClipping = false),
        )
        assertNotNull(applied)
        applied!!
        assertEquals(-6.5f, applied.tagGainDb!!, 1e-4f)
        assertEquals(-4.5f, applied.requestedGainDb, 1e-4f)
        assertEquals(-4.5f, applied.appliedGainDb, 1e-4f)
        assertEquals(0.95f, applied.peak!!, 1e-4f)
        assertFalse(applied.limitedByPeak)
        assertFalse(applied.usedFallback)
        assertTrue(applied.source.contains("pista"))
    }

    @Test
    fun albumModePrefersAlbumTagAndFallsBackToTrackTag() {
        val album = ReplayGainCalculator.compute(
            tagged,
            ReplayGainSettings(mode = ReplayGainMode.ALBUM, preampDb = 1f, preventClipping = false),
        )!!
        assertEquals(-8.0f, album.tagGainDb!!, 1e-4f)
        assertEquals(-7.0f, album.appliedGainDb, 1e-4f)
        assertEquals(0.98f, album.peak!!, 1e-4f)
        assertTrue(album.source.contains("álbum"))

        val onlyTrack = tagged.copy(replayGainAlbumDb = null, replayGainAlbumPeak = null)
        val fallback = ReplayGainCalculator.compute(
            onlyTrack,
            ReplayGainSettings(mode = ReplayGainMode.ALBUM, preventClipping = false),
        )!!
        assertEquals(-6.5f, fallback.tagGainDb!!, 1e-4f)
        assertTrue(fallback.source.contains("sin ganancia"))
    }

    @Test
    fun untaggedTrackUsesFallbackGain() {
        val plain = Track(id = "t2", title = "Sin etiquetas")
        val applied = ReplayGainCalculator.compute(
            plain,
            ReplayGainSettings(mode = ReplayGainMode.TRACK, fallbackDb = -3f, preampDb = -1f),
        )!!
        assertTrue(applied.usedFallback)
        assertNull(applied.tagGainDb)
        assertEquals(-4f, applied.appliedGainDb, 1e-4f)
        assertTrue(applied.source.contains("respaldo"))
        assertTrue(applied.summary.contains("−4.0 dB"))
        assertFalse(applied.summary.contains("limitada"))
    }

    @Test
    fun peakCeilingLimitsBoostWhenPreventClippingIsOn() {
        // Pico 0,5 → techo de +6,02 dB; pedimos +9 dB.
        val loud = Track(
            id = "t3",
            title = "Pico alto",
            replayGainTrackDb = 3f,
            replayGainTrackPeak = 0.5f,
        )
        val limited = ReplayGainCalculator.compute(
            loud,
            ReplayGainSettings(mode = ReplayGainMode.TRACK, preampDb = 6f, preventClipping = true),
        )!!
        assertEquals(9f, limited.requestedGainDb, 1e-4f)
        assertEquals(6.0206f, limited.appliedGainDb, 1e-3f)
        assertTrue(limited.limitedByPeak)
        assertTrue(limited.summary.contains("limitada por el pico"))
        assertTrue(limited.summary.contains("+9.0 dB"))
        assertTrue(limited.summary.contains("+6.0 dB"))

        val unlimited = ReplayGainCalculator.compute(
            loud,
            ReplayGainSettings(mode = ReplayGainMode.TRACK, preampDb = 6f, preventClipping = false),
        )!!
        assertEquals(9f, unlimited.appliedGainDb, 1e-4f)
        assertFalse(unlimited.limitedByPeak)
    }

    @Test
    fun quietPeakDoesNotLimitCuttingGain() {
        val applied = ReplayGainCalculator.compute(
            tagged,
            ReplayGainSettings(mode = ReplayGainMode.TRACK, preampDb = -4f, preventClipping = true),
        )!!
        assertEquals(-10.5f, applied.appliedGainDb, 1e-4f)
        assertFalse(applied.limitedByPeak)
    }

    @Test
    fun gainFormattingUsesSignAndUnicodeMinus() {
        assertEquals("0.0 dB", formatGainDb(0f))
        assertEquals("0.0 dB", formatGainDb(-0.02f))
        assertEquals("+3.0 dB", formatGainDb(3.04f))
        assertEquals("−2.5 dB", formatGainDb(-2.5f))
        assertEquals("+6.0 dB", formatGainDb(6f))
    }
}

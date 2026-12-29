package com.pedro.surco.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class EqualizerCurveTest {

    private val fs = 48000.0

    @Test
    fun lowShelfBoostsLowsAndLeavesHighsAlone() {
        val shelf = BiquadDesign.design(EqFilterType.LOW_SHELF, fs, 100.0, 0.70710678, 6.0)!!
        assertEquals(6.0, shelf.magnitudeDb(30.0, fs), 0.15)
        assertEquals(3.0, shelf.magnitudeDb(100.0, fs), 0.15)
        assertEquals(0.0, shelf.magnitudeDb(5000.0, fs), 0.1)

        val cut = BiquadDesign.design(EqFilterType.LOW_SHELF, fs, 100.0, 0.70710678, -6.0)!!
        assertEquals(-6.0, cut.magnitudeDb(30.0, fs), 0.15)
        assertEquals(-3.0, cut.magnitudeDb(100.0, fs), 0.15)
    }

    @Test
    fun highShelfBoostsHighsAndLeavesLowsAlone() {
        val shelf = BiquadDesign.design(EqFilterType.HIGH_SHELF, fs, 8000.0, 0.70710678, 6.0)!!
        assertEquals(0.0, shelf.magnitudeDb(100.0, fs), 0.1)
        assertEquals(3.0, shelf.magnitudeDb(8000.0, fs), 0.15)
        assertEquals(6.0, shelf.magnitudeDb(18000.0, fs), 0.2)

        val cut = BiquadDesign.design(EqFilterType.HIGH_SHELF, fs, 8000.0, 0.70710678, -6.0)!!
        assertEquals(-6.0, cut.magnitudeDb(18000.0, fs), 0.2)
    }

    @Test
    fun designSkipsZeroGainAndFrequenciesAboveNyquist() {
        assertNull(BiquadDesign.design(EqFilterType.PEAKING, fs, 1000.0, 1.4, 0.0))
        assertNull(BiquadDesign.design(EqFilterType.PEAKING, 44100.0, 20000.0, 1.4, 3.0))
        assertNull(BiquadDesign.design(EqFilterType.PEAKING, 0.0, 1000.0, 1.4, 3.0))
        assertNotNull(BiquadDesign.design(EqFilterType.PEAKING, fs, 1000.0, 1.4, 3.0))
    }

    @Test
    fun graphicResponseMatchesBandsAndPreamp() {
        assertEquals(10, BANDS.size)
        assertEquals(1000, BANDS[5].freqHz)
        val zero = List(BANDS.size) { 0f }
        val flat = EqSettings(enabled = true, gainsDb = zero)
        assertEquals(0.0, EqResponse.totalDb(flat, 1000.0, fs), 1e-6)
        assertTrue(flat.activeFilters().isEmpty())

        val gains = zero.toMutableList().also { it[5] = 6f }
        val boosted = EqSettings(enabled = true, gainsDb = gains, presetId = PRESET_CUSTOM, preampDb = -3f)
        assertEquals(1, boosted.activeFilters().size)
        assertEquals(3.0, EqResponse.totalDb(boosted, 1000.0, fs), 0.15) // −3 de preamp + 6 de campana
        assertEquals(-3.0, EqResponse.totalDb(boosted, 60.0, fs), 0.3) // lejos de la campana solo queda el preamp
    }

    @Test
    fun parametricModeUsesOnlyNonZeroCustomFilters() {
        val filters = listOf(
            EqFilter(EqFilterType.LOW_SHELF, 100f, 0.707f, 6f),
            EqFilter(EqFilterType.PEAKING, 1000f, 1.4f, 0f),
            EqFilter(EqFilterType.HIGH_SHELF, 8000f, 0.707f, 3f),
        )
        val settings = EqSettings(
            enabled = true,
            useParametric = true,
            filters = filters,
            gainsDb = List(BANDS.size) { 5f }, // en modo paramétrico las bandas gráficas no cuentan
        )
        val active = settings.activeFilters()
        assertEquals(2, active.size)
        assertTrue(active.none { abs(it.gainDb) < 0.01f })
        assertEquals(6.0, EqResponse.totalDb(settings, 30.0, fs), 0.35)
        assertEquals(3.0, EqResponse.totalDb(settings, 18000.0, fs), 0.2)
    }

    @Test
    fun autoEqParserReadsPreampFiltersAndIgnoresDisabledOrUnknown() {
        val text = """
            Preamp: -6.2 dB
            Filter 1: ON PK Fc 105 Hz Gain 4.5 dB Q 1.20
            Filter 2: ON LSC Fc 120 Hz Gain 3.0 dB Q 0.70
            Filter 3: ON HSC Fc 8500 Hz Gain -2.5 dB Q 0.70
            Filter 4: OFF PK Fc 1000 Hz Gain 9.0 dB Q 1.00
            Filter 5: ON LPQ Fc 1000 Hz Gain 3.0 dB Q 0.70
            Filter 6: ON PK Fc 5 Hz Gain 40 dB Q 99
        """.trimIndent()
        val result = AutoEqParser.parse(text)
        assertEquals(-6.2f, result.preampDb!!, 1e-4f)
        assertEquals(4, result.filters.size)
        assertEquals(2, result.ignoredFilters)

        val first = result.filters[0]
        assertEquals(EqFilterType.PEAKING, first.type)
        assertEquals(105f, first.freqHz, 1e-3f)
        assertEquals(4.5f, first.gainDb, 1e-3f)
        assertEquals(1.2f, first.q, 1e-3f)
        assertEquals(EqFilterType.LOW_SHELF, result.filters[1].type)
        assertEquals(EqFilterType.HIGH_SHELF, result.filters[2].type)
        assertEquals(-2.5f, result.filters[2].gainDb, 1e-3f)

        // Los valores fuera de rango se recortan a los límites del ecualizador.
        val clamped = result.filters[3]
        assertEquals(EQ_FREQ_MIN, clamped.freqHz, 1e-3f)
        assertEquals(EQ_FILTER_GAIN_MAX, clamped.gainDb, 1e-3f)
        assertEquals(EQ_Q_MAX, clamped.q, 1e-3f)
    }

    @Test
    fun autoEqParserClampsPreampAndCapsFilterCount() {
        val lines = buildString {
            appendLine("Preamp: 15 dB")
            for (i in 1..20) appendLine("Filter $i: ON PK Fc ${100 * i} Hz Gain 1.0 dB Q 1.0")
        }
        val capped = AutoEqParser.parse(lines)
        assertEquals(EQ_PREAMP_MAX_DB, capped.preampDb!!, 1e-4f)
        assertEquals(EQ_FILTER_MAX, capped.filters.size)
        assertEquals(4, capped.ignoredFilters)

        val low = AutoEqParser.parse("Preamp: -30 dB\nFilter 1: ON PK Fc 1000 Hz Gain 2.0 dB Q 1.0")
        assertEquals(EQ_PREAMP_MIN_DB, low.preampDb!!, 1e-4f)
        // Sin línea Preamp el lector no inventa ganancia.
        assertNull(AutoEqParser.parse("Filter 1: ON PK Fc 1000 Hz Gain 2.0 dB Q 1.0").preampDb)
        // Acepta comas decimales y nombres de filtro alternativos.
        val comma = AutoEqParser.parse("Preamp: -2,5 dB\nFilter 1: ON PEQ Fc 250,5 Hz Gain 1,5 dB Q 0,9")
        assertEquals(-2.5f, comma.preampDb!!, 1e-4f)
        assertEquals(EqFilterType.PEAKING, comma.filters.single().type)
        assertEquals(250.5f, comma.filters.single().freqHz, 1e-3f)
        assertEquals(1.5f, comma.filters.single().gainDb, 1e-3f)
        assertEquals(0.9f, comma.filters.single().q, 1e-3f)
        assertTrue(AutoEqParser.parse("texto sin filtros").filters.isEmpty())
    }

    @Test
    fun autoEqParserCountsMalformedFiltersAsIgnored() {
        val text = """
            Filter 1: ON PK Fc abc Hz Gain 2.0 dB Q 1.0
            Filter 2: ON PK Fc 1000 Hz Gain mucho dB Q 1.0
            Filter 3: ON PK Fc 1000 Hz Gain 3.0 dB
        """.trimIndent()
        val result = AutoEqParser.parse(text)
        assertEquals(1, result.filters.size)
        assertEquals(2, result.ignoredFilters)
        val only = result.filters.single()
        assertEquals(3f, only.gainDb, 1e-4f)
        assertEquals(0.707f, only.q, 1e-3f)
    }

    @Test
    fun finiteClampedRejectsNaNInfinityAndClampsRange() {
        assertEquals(5f, Float.NaN.finiteClamped(-1f, 10f, 5f), 0f)
        assertEquals(5f, Float.POSITIVE_INFINITY.finiteClamped(-1f, 10f, 5f), 0f)
        assertEquals(5f, Float.NEGATIVE_INFINITY.finiteClamped(-1f, 10f, 5f), 0f)
        assertEquals(10f, 20f.finiteClamped(-1f, 10f), 0f)
        assertEquals(-1f, (-20f).finiteClamped(-1f, 10f), 0f)
        assertEquals(3.5f, 3.5f.finiteClamped(-1f, 10f), 0f)
        // Fallback por defecto: 0.
        assertEquals(0f, Float.NaN.finiteClamped(-12f, 12f), 0f)
    }
}

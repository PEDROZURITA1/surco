package com.pedro.surco.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SpectrumAnalyzerTest {

    private fun sine(freqHz: Double, amplitude: Double, sampleRate: Int, size: Int = SpectrumAnalyzer.WINDOW): FloatArray =
        FloatArray(size) { i -> (amplitude * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat() }

    @Test
    fun sineAtOneKilohertzLightsItsLogBand() {
        val levels = SpectrumAnalyzer.analyze(sine(1000.0, 0.8, 48000), 48000)
        assertEquals(SpectrumBus.BANDS, levels.size)
        val peakBand = levels.indices.maxByOrNull { levels[it] }!!
        assertTrue("Banda pico inesperada: $peakBand", peakBand in 16..18)
        assertTrue("Nivel bajo: ${levels[peakBand]}", levels[peakBand] > 0.7f)
        assertTrue(levels.all { it in 0f..1f })
        assertTrue("Las bandas lejanas deben quedar bajas", levels[0] < 0.2f && levels[SpectrumBus.BANDS - 1] < 0.2f)
    }

    @Test
    fun higherToneMovesThePeakToAHigherBand() {
        val low = SpectrumAnalyzer.analyze(sine(120.0, 0.8, 48000), 48000)
        val high = SpectrumAnalyzer.analyze(sine(6000.0, 0.8, 48000), 48000)
        val lowBand = low.indices.maxByOrNull { low[it] }!!
        val highBand = high.indices.maxByOrNull { high[it] }!!
        assertTrue("graves=$lowBand agudos=$highBand", highBand > lowBand + 8)
        assertTrue(low[lowBand] > 0.7f && high[highBand] > 0.7f)
    }

    @Test
    fun silenceStaysAtZeroAndInvalidBuffersAreIgnored() {
        val silent = SpectrumAnalyzer.analyze(FloatArray(SpectrumAnalyzer.WINDOW), 48000)
        assertTrue(silent.all { it == 0f })
        val short = SpectrumAnalyzer.analyze(FloatArray(512) { 0.5f }, 48000)
        assertTrue(short.all { it == 0f })
        val invalidRate = SpectrumAnalyzer.analyze(FloatArray(SpectrumAnalyzer.WINDOW) { 0.5f }, 0)
        assertTrue(invalidRate.all { it == 0f })
    }

    @Test
    fun previousSpectrumDecaysAndActsAsFloor() {
        val previous = FloatArray(SpectrumBus.BANDS) { 1f }
        val decayed = SpectrumAnalyzer.analyze(FloatArray(SpectrumAnalyzer.WINDOW), 48000, previous, decay = 0.82f)
        assertTrue(decayed.all { abs(it - 0.82f) < 1e-4f })
        val noDecay = SpectrumAnalyzer.analyze(FloatArray(SpectrumAnalyzer.WINDOW), 48000, previous, decay = 0f)
        assertTrue(noDecay.all { it == 0f })
        // La caída nunca tapa un pico actual más alto.
        val loud = SpectrumAnalyzer.analyze(sine(1000.0, 0.8, 48000), 48000, FloatArray(SpectrumBus.BANDS) { 0.1f }, decay = 0.82f)
        val peakBand = loud.indices.maxByOrNull { loud[it] }!!
        assertTrue(loud[peakBand] > 0.8f)
    }

    @Test
    fun spectrumBusSnapshotsAreDefensiveCopiesAndClearResets() {
        val values = FloatArray(SpectrumBus.BANDS) { (it + 1) / 32f }
        SpectrumBus.publish(values, 1234L)
        assertEquals(1234L, SpectrumBus.lastUpdateMs)
        val snap = SpectrumBus.snapshot()
        assertEquals(SpectrumBus.BANDS, snap.size)
        assertEquals(1f / 32f, snap[0], 1e-6f)
        snap[0] = 0f
        assertEquals(1f / 32f, SpectrumBus.snapshot()[0], 1e-6f)
        SpectrumBus.clear()
        assertArrayEquals(FloatArray(SpectrumBus.BANDS), SpectrumBus.snapshot(), 0f)
    }

    @Test
    fun collectorPublishesAfterAFullWindowAndResetKeepsWorking() {
        SpectrumBus.clear()
        val collector = SpectrumCollector(48000)
        collector.reset()
        val beforeMs = System.nanoTime() / 1_000_000L
        val tone = sine(440.0, 0.5, 48000)
        for (sample in tone) collector.push(sample)
        assertTrue("El colector debe publicar tras llenar la ventana", SpectrumBus.lastUpdateMs >= beforeMs)
        assertEquals(SpectrumBus.BANDS, SpectrumBus.snapshot().size)
        collector.reset()
        for (sample in tone) collector.push(sample)
    }
}

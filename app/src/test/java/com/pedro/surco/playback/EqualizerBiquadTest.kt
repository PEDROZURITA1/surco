package com.pedro.surco.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class EqualizerBiquadTest {

    @Test
    fun zeroGainPassesSignalUnchanged() {
        val filter = PeakingBiquad(maxChannels = 2)
        filter.configure(sampleRate = 48000, freqHz = 1000.0, q = EQ_Q, gainDb = 0.0)
        val input = 0.42
        assertEquals(input, filter.process(0, input), 1e-12)
    }

    @Test
    fun boostIncreasesCenterFrequencyMagnitude() {
        val sampleRate = 48000
        val freq = 1000.0
        val filter = PeakingBiquad(maxChannels = 2)
        filter.configure(sampleRate = sampleRate, freqHz = freq, q = EQ_Q, gainDb = 6.0)

        var inEnergy = 0.0
        var outEnergy = 0.0
        val total = 4800
        for (n in 0 until total) {
            val x = 0.25 * sin(2.0 * PI * freq * n / sampleRate)
            val y = filter.process(0, x)
            if (n >= total / 2) { // ignore initial transient
                inEnergy += x * x
                outEnergy += y * y
            }
        }
        val gainDbMeasured = 20.0 * kotlin.math.log10(sqrt(outEnergy / inEnergy))
        assertEquals(6.0, gainDbMeasured, 0.25)
    }

    @Test
    fun aboveNyquistLimitBecomesBypass() {
        val filter = PeakingBiquad(maxChannels = 2)
        filter.configure(sampleRate = 44100, freqHz = 21000.0, q = EQ_Q, gainDb = 12.0)
        assertEquals(0.3, filter.process(0, 0.3), 1e-12)
    }

    @Test
    fun reconfiguringActiveBandWithoutResetPreservesOutputContinuity() {
        val filter = PeakingBiquad(maxChannels = 2)
        filter.configure(48000, 1000.0, EQ_Q, gainDb = 3.0, resetState = true)
        var last = 0.0
        for (n in 0 until 200) {
            last = filter.process(0, 0.4 * sin(2.0 * PI * 1000.0 * n / 48000.0))
        }
        filter.configure(48000, 1000.0, EQ_Q, gainDb = 3.5, resetState = false)
        val next = filter.process(0, 0.4 * sin(2.0 * PI * 1000.0 * 200 / 48000.0))
        assertTrue("Expected smooth transition, got jump from $last to $next", abs(next - last) < 0.2)
    }
}

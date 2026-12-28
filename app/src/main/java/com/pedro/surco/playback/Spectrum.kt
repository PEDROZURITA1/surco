package com.pedro.surco.playback

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Último espectro calculado por el hilo de audio; la UI lo lee sin bloquear. */
object SpectrumBus {
    const val BANDS = 32

    @Volatile
    var enabled: Boolean = false

    @Volatile
    private var bands: FloatArray = FloatArray(BANDS)

    @Volatile
    var lastUpdateMs: Long = 0L
        private set

    fun publish(values: FloatArray, nowMs: Long) {
        bands = values
        lastUpdateMs = nowMs
    }

    fun snapshot(): FloatArray = bands.copyOf()

    fun clear() {
        bands = FloatArray(BANDS)
    }
}

/** FFT radix-2 y reducción a bandas logarítmicas normalizadas entre 0 y 1. */
object SpectrumAnalyzer {
    const val WINDOW = 1024
    private const val MIN_FREQ = 30.0
    private const val MAX_FREQ = 18000.0
    private const val FLOOR_DB = -66.0

    fun analyze(
        samples: FloatArray,
        sampleRate: Int,
        previous: FloatArray? = null,
        decay: Float = 0.82f,
    ): FloatArray {
        val n = WINDOW
        val out = FloatArray(SpectrumBus.BANDS)
        if (sampleRate <= 0 || samples.size < n) return out
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        for (i in 0 until n) {
            val window = 0.5 - 0.5 * cos(2.0 * PI * i / (n - 1))
            re[i] = samples[i] * window
        }
        fft(re, im)
        val binHz = sampleRate.toDouble() / n
        val top = minOf(MAX_FREQ, sampleRate * 0.475)
        val span = log10(top / MIN_FREQ)
        val half = n / 2.0
        for (b in 0 until SpectrumBus.BANDS) {
            val fLow = MIN_FREQ * 10.0.pow(span * b / SpectrumBus.BANDS)
            val fHigh = MIN_FREQ * 10.0.pow(span * (b + 1) / SpectrumBus.BANDS)
            val k0 = max(1, floor(fLow / binHz).toInt())
            val k1 = max(k0, ceil(fHigh / binHz).toInt()).coerceAtMost(n / 2)
            var peak = 0.0
            for (k in k0..k1) {
                val magnitude = sqrt(re[k] * re[k] + im[k] * im[k]) / half
                if (magnitude > peak) peak = magnitude
            }
            // La ventana de Hann reduce la amplitud a la mitad: se compensa con el factor 2.
            val db = 20.0 * log10(peak * 2.0 + 1e-7)
            val level = ((db - FLOOR_DB) / -FLOOR_DB).coerceIn(0.0, 1.0).toFloat()
            val decayed = (previous?.getOrNull(b) ?: 0f) * decay
            out[b] = max(level, decayed)
        }
        return out
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wRe = cos(angle)
            val wIm = sin(angle)
            var i = 0
            while (i < n) {
                var curRe = 1.0
                var curIm = 0.0
                val halfLen = len / 2
                for (k in 0 until halfLen) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + halfLen] * curRe - im[i + k + halfLen] * curIm
                    val vIm = re[i + k + halfLen] * curIm + im[i + k + halfLen] * curRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + halfLen] = uRe - vRe
                    im[i + k + halfLen] = uIm - vIm
                    val nextRe = curRe * wRe - curIm * wIm
                    curIm = curRe * wIm + curIm * wRe
                    curRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}

/** Acumula muestras del hilo de audio y publica un espectro suavizado como máximo cada 20 ms. */
class SpectrumCollector(private val sampleRate: Int) {
    private val buffer = FloatArray(SpectrumAnalyzer.WINDOW)
    private var index = 0
    private var smoothed: FloatArray? = null
    private var lastPublishNs = 0L

    fun push(sample: Float) {
        buffer[index++] = sample
        if (index < buffer.size) return
        index = 0
        val now = System.nanoTime()
        if (now - lastPublishNs < PUBLISH_INTERVAL_NS) return
        lastPublishNs = now
        val result = SpectrumAnalyzer.analyze(buffer, sampleRate, smoothed)
        smoothed = result
        SpectrumBus.publish(result, now / 1_000_000L)
    }

    fun reset() {
        index = 0
        smoothed = null
    }

    companion object {
        private const val PUBLISH_INTERVAL_NS = 20_000_000L
    }
}

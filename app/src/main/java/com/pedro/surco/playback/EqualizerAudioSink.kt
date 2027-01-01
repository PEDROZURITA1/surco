package com.pedro.surco.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.tanh

/** Biquad genérico (campana o shelf) con estado independiente por canal. */
internal class BiquadFilter(private val maxChannels: Int) {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var active = false
    private val z1 = DoubleArray(maxChannels)
    private val z2 = DoubleArray(maxChannels)

    fun configure(
        sampleRate: Int,
        type: EqFilterType,
        freqHz: Double,
        q: Double,
        gainDb: Double,
        resetState: Boolean = true,
    ) {
        if (resetState) reset()
        val coeff = BiquadDesign.design(type, sampleRate.toDouble(), freqHz, q, gainDb)
        if (coeff == null) {
            b0 = 1.0
            b1 = 0.0
            b2 = 0.0
            a1 = 0.0
            a2 = 0.0
            active = false
            return
        }
        b0 = coeff.b0
        b1 = coeff.b1
        b2 = coeff.b2
        a1 = coeff.a1
        a2 = coeff.a2
        active = true
    }

    fun reset() {
        z1.fill(0.0)
        z2.fill(0.0)
    }

    fun process(channel: Int, x: Double): Double {
        if (!active) return x
        val y = b0 * x + z1[channel]
        z1[channel] = b1 * x - a1 * y + z2[channel]
        z2[channel] = b2 * x - a2 * y
        return y
    }
}

/** Filtro peaking de segundo orden (receta RBJ); se conserva por compatibilidad con las pruebas. */
internal class PeakingBiquad(private val maxChannels: Int) {
    private val inner = BiquadFilter(maxChannels)

    fun configure(sampleRate: Int, freqHz: Double, q: Double, gainDb: Double, resetState: Boolean = true) {
        inner.configure(sampleRate, EqFilterType.PEAKING, freqHz, q, gainDb, resetState)
    }

    fun reset() = inner.reset()

    fun process(channel: Int, x: Double): Double = inner.process(channel, x)
}

/**
 * Cadena de procesado en float64: ReplayGain suavizado, preamp y filtros del ecualizador
 * (10 bandas gráficas o paramétrico), mono, balance y crossfeed. Se actualiza sola cuando
 * cambian las revisiones de los controladores.
 */
internal class AudioDspProcessor(
    private val eqController: EqualizerController,
    private val fxController: AudioFxController,
    val channels: Int,
    val sampleRate: Int,
) {
    private val graphicBands = Array(BANDS.size) { BiquadFilter(channels) }
    private val parametricBands = Array(EQ_FILTER_MAX) { BiquadFilter(channels) }
    private val graphicSignature = FloatArray(BANDS.size) { Float.NaN }
    private var parametricSignature: List<EqFilter>? = null

    private var lastEqRevision = Long.MIN_VALUE
    private var lastFxRevision = Long.MIN_VALUE
    private var lastGainRevision = Long.MIN_VALUE
    private var snapGainOnNextRefresh = true

    // Ecualizador
    private var eqEnabled = false
    private var eqPreamp = 1.0
    private var useParametric = false
    private var graphicCount = 0
    private var parametricSlots = 0
    private var parametricCount = 0
    private var eqShaping = false

    // ReplayGain y efectos
    private var rgTarget = 1.0
    private var rgCurrent = 1.0
    private var limiter = false
    private var crossfeed = false
    private var crossfeedLevel = 0.3f
    private var mono = false
    private var balance = 0f
    private var fxActive = false
    private var directGain = 1.0
    private var crossGain = 0.0
    private val crossfeedCoeff: Double
    private val delaySamples: Int
    private val delayL: DoubleArray
    private val delayR: DoubleArray
    private var delayIndex = 0
    private var lpL = 0.0
    private var lpR = 0.0
    private var spectrumCollector: SpectrumCollector? = null

    init {
        delaySamples = max(1, (0.0003 * sampleRate).toInt())
        delayL = DoubleArray(delaySamples)
        delayR = DoubleArray(delaySamples)
        crossfeedCoeff = 1.0 - exp(-2.0 * PI * 700.0 / sampleRate)
    }

    fun refresh() {
        val eq = eqController.audioSnapshot
        if (eq.revision != lastEqRevision) {
            val first = lastEqRevision == Long.MIN_VALUE
            lastEqRevision = eq.revision
            eqEnabled = eq.enabled
            eqPreamp = 10.0.pow(eq.preampDb.toDouble() / 20.0)
            useParametric = eq.useParametric

            var active = 0
            for (i in graphicBands.indices) {
                val gain = eq.gainsDb.getOrElse(i) { 0f }
                if (first || graphicSignature[i] != gain) {
                    graphicBands[i].configure(sampleRate, EqFilterType.PEAKING, BANDS[i].freqHz.toDouble(), EQ_Q, gain.toDouble(), resetState = first)
                    graphicSignature[i] = gain
                }
                if (abs(gain) >= 0.01f) active++
            }
            graphicCount = active

            val filters = eq.filters.take(EQ_FILTER_MAX)
            if (first || filters != parametricSignature) {
                var count = 0
                for (i in parametricBands.indices) {
                    val filter = filters.getOrNull(i)
                    if (filter == null || abs(filter.gainDb) < 0.01f) {
                        parametricBands[i].configure(sampleRate, EqFilterType.PEAKING, 1000.0, 1.0, 0.0, resetState = false)
                        continue
                    }
                    parametricBands[i].configure(sampleRate, filter.type, filter.freqHz.toDouble(), filter.q.toDouble(), filter.gainDb.toDouble(), resetState = first)
                    count++
                }
                parametricSignature = filters
                parametricSlots = filters.size
                parametricCount = count
            }
            eqShaping = if (useParametric) parametricCount > 0 else graphicCount > 0
        }

        val fx = fxController.audioFx
        if (fx.revision != lastFxRevision) {
            val first = lastFxRevision == Long.MIN_VALUE
            val delayChanged = first || crossfeed != fx.crossfeed || crossfeedLevel != fx.crossfeedLevel
            lastFxRevision = fx.revision
            crossfeed = fx.crossfeed
            crossfeedLevel = fx.crossfeedLevel.coerceIn(0f, 1f)
            mono = fx.mono
            balance = fx.balance.coerceIn(-1f, 1f)
            fxActive = crossfeed || mono || abs(balance) >= 0.005f
            directGain = 1.0 - crossfeedLevel * 0.35
            crossGain = crossfeedLevel * 0.55
            if (delayChanged) resetCrossfeed()
        }

        val gainRevision = fxController.audioRevisionValue
        if (gainRevision != lastGainRevision) {
            lastGainRevision = gainRevision
            rgTarget = fxController.audioGainLinear.toDouble()
            val rg = fxController.audioReplayGain
            limiter = rg.mode != ReplayGainMode.OFF && rg.preventClipping
            if (snapGainOnNextRefresh) {
                rgCurrent = rgTarget
                snapGainOnNextRefresh = false
            }
        }

        if (SpectrumBus.enabled && spectrumCollector == null) {
            spectrumCollector = SpectrumCollector(sampleRate)
        }
    }

    fun reset() {
        graphicBands.forEach { it.reset() }
        parametricBands.forEach { it.reset() }
        resetCrossfeed()
        spectrumCollector?.reset()
        snapGainOnNextRefresh = true
    }

    private fun resetCrossfeed() {
        delayL.fill(0.0)
        delayR.fill(0.0)
        lpL = 0.0
        lpR = 0.0
        delayIndex = 0
    }

    val isEnabled: Boolean get() = eqEnabled
    val hasShaping: Boolean get() = eqShaping

    fun processFrame(input: DoubleArray, output: FloatArray) {
        // El limitador también cuenta como trabajo: con ReplayGain activo y ganancia 1.0 hay que
        // aplicar el limitador suave en vez de recortar en seco a ±1.
        val anyWork = limiter || (eqEnabled && (eqShaping || abs(eqPreamp - 1.0) > 1e-6)) ||
            rgTarget != 1.0 || rgCurrent != 1.0 || fxActive
        if (!anyWork) {
            for (c in 0 until channels) output[c] = input[c].coerceIn(-1.0, 1.0).toFloat()
            feedSpectrum(output)
            return
        }

        if (rgCurrent != rgTarget) {
            rgCurrent += (rgTarget - rgCurrent) * 0.002
            if (abs(rgTarget - rgCurrent) < 1e-5) rgCurrent = rgTarget
        }
        val gain = rgCurrent * (if (eqEnabled) eqPreamp else 1.0)
        for (c in 0 until channels) {
            var v = input[c] * gain
            if (eqEnabled && eqShaping) {
                if (useParametric) {
                    for (i in 0 until parametricSlots) v = parametricBands[i].process(c, v)
                } else {
                    for (band in graphicBands) v = band.process(c, v)
                }
            }
            output[c] = v.toFloat()
        }

        if (fxActive) {
            if (channels >= 2) {
                var l = output[0].toDouble()
                var r = output[1].toDouble()
                if (mono) {
                    val m = (l + r) * 0.5
                    l = m
                    r = m
                }
                if (balance > 0f) l *= (1f - balance).toDouble() else if (balance < 0f) r *= (1f + balance).toDouble()
                if (crossfeed) {
                    lpL += crossfeedCoeff * (l - lpL)
                    lpR += crossfeedCoeff * (r - lpR)
                    val delayedL = delayL[delayIndex]
                    val delayedR = delayR[delayIndex]
                    delayL[delayIndex] = lpL
                    delayR[delayIndex] = lpR
                    delayIndex = if (delayIndex + 1 >= delaySamples) 0 else delayIndex + 1
                    output[0] = (l * directGain + delayedR * crossGain).toFloat()
                    output[1] = (r * directGain + delayedL * crossGain).toFloat()
                } else {
                    output[0] = l.toFloat()
                    output[1] = r.toFloat()
                }
            }
        }

        for (c in 0 until channels) {
            var v = output[c]
            if (limiter) v = softLimit(v)
            output[c] = v.coerceIn(-1f, 1f)
        }
        feedSpectrum(output)
    }

    private fun softLimit(x: Float): Float {
        val a = abs(x)
        if (a <= 0.9f) return x
        val limited = 0.9f + 0.1f * tanh((a - 0.9f) / 0.1f)
        return if (x < 0f) -limited else limited
    }

    private fun feedSpectrum(out: FloatArray) {
        val collector = spectrumCollector ?: return
        if (!SpectrumBus.enabled) return
        var sum = 0f
        for (c in 0 until channels) sum += out[c]
        collector.push(sum / channels)
    }
}

/**
 * Envoltorio de [AudioSink] que convierte cualquier PCM entero (8/16/24/32 bits) o flotante a
 * PCM float32, aplica el DSP (ecualizador, ReplayGain y efectos) y entrega el resultado a un
 * [androidx.media3.exoplayer.audio.DefaultAudioSink] configurado con salida float.
 */
@OptIn(UnstableApi::class)
class EqualizerAudioSink(
    delegate: AudioSink,
    private val equalizerController: EqualizerController,
    private val fxController: AudioFxController,
) : ForwardingAudioSink(delegate) {

    private var processing = false
    private var encoding = C.ENCODING_INVALID
    private var bytesPerSample = 2
    private var processor: AudioDspProcessor? = null
    private var pending: ByteBuffer? = null
    private var pendingPtsUs = 0L
    private var pendingAccessUnits = 0
    private var floatBuffer: ByteBuffer? = null
    private var frameInput = DoubleArray(2)
    private var frameOutput = FloatArray(2)

    // Media3 1.11 hizo final configure(Format, Int, IntArray?) en ForwardingAudioSink y
    // delega en esta overload con AudioSinkConfig, que es la que hay que seguir sobrescribiendo.
    override fun configure(config: AudioSink.AudioSinkConfig) {
        pending = null
        processor = null
        processing = false
        encoding = C.ENCODING_INVALID

        val inputFormat = config.format
        val inEncoding = inputFormat.pcmEncoding
        val channels = inputFormat.channelCount
        val sampleRate = inputFormat.sampleRate
        val bytes = when (inEncoding) {
            C.ENCODING_PCM_8BIT -> 1
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT -> 4
            C.ENCODING_PCM_FLOAT -> 4
            else -> 0
        }
        val isRawPcm = MimeTypes.AUDIO_RAW == inputFormat.sampleMimeType
        if (isRawPcm && bytes > 0 && channels > 0 && sampleRate > 0) {
            val floatFormat = inputFormat.buildUpon()
                .setPcmEncoding(C.ENCODING_PCM_FLOAT)
                .build()
            processor = AudioDspProcessor(equalizerController, fxController, channels, sampleRate)
            frameInput = DoubleArray(channels)
            frameOutput = FloatArray(channels)
            encoding = inEncoding
            bytesPerSample = bytes
            processing = true
            val floatConfig = AudioSink.AudioSinkConfig.Builder(floatFormat)
                .setPreferredBufferSizeOverride(0)
                .setOutputChannelMapping(config.outputChannelMapping)
                .setTimeline(config.timeline)
                .setMediaPeriodId(config.mediaPeriodId)
                .build()
            super.configure(floatConfig)
        } else {
            super.configure(config)
        }
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int,
    ): Boolean {
        val proc = processor
        if (!processing || proc == null) {
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }

        val waiting = pending
        if (waiting != null) {
            if (!super.handleBuffer(waiting, pendingPtsUs, pendingAccessUnits)) return false
            pending = null
        }
        if (!buffer.hasRemaining()) return true

        proc.refresh()
        val converted = convert(buffer, proc) ?: return true
        if (!converted.hasRemaining()) return true

        pending = converted
        pendingPtsUs = presentationTimeUs
        pendingAccessUnits = encodedAccessUnitCount
        if (super.handleBuffer(converted, presentationTimeUs, encodedAccessUnitCount)) {
            pending = null
            return true
        }
        return false
    }

    private fun convert(buffer: ByteBuffer, proc: AudioDspProcessor): ByteBuffer? {
        val channels = proc.channels
        val frameBytes = bytesPerSample * channels
        val frames = buffer.remaining() / frameBytes
        if (frames <= 0) {
            buffer.position(buffer.limit())
            return null
        }

        val outBytes = frames * channels * 4
        var out = floatBuffer
        if (out == null || out.capacity() < outBytes) {
            val capacity = max(outBytes, 64 * 1024)
            out = ByteBuffer.allocateDirect(capacity).order(ByteOrder.LITTLE_ENDIAN)
            floatBuffer = out
        } else {
            out.clear()
        }

        val source = buffer.duplicate().order(buffer.order())
        val inputEncoding = encoding
        val input = frameInput
        val output = frameOutput
        for (frame in 0 until frames) {
            for (channel in 0 until channels) {
                input[channel] = when (inputEncoding) {
                    C.ENCODING_PCM_8BIT -> ((source.get().toInt() and 0xFF) - 128) / 128.0
                    C.ENCODING_PCM_16BIT -> source.getShort() / 32768.0
                    C.ENCODING_PCM_24BIT -> {
                        val b0 = source.get().toInt() and 0xFF
                        val b1 = source.get().toInt() and 0xFF
                        val b2 = source.get().toInt() and 0xFF
                        val raw = b0 or (b1 shl 8) or (b2 shl 16)
                        val signed = if (raw and 0x800000 != 0) raw or -0x1000000 else raw
                        signed / 8388608.0
                    }
                    C.ENCODING_PCM_32BIT -> source.getInt() / 2147483648.0
                    C.ENCODING_PCM_FLOAT -> source.getFloat().toDouble()
                    else -> 0.0
                }
            }
            proc.processFrame(input, output)
            for (channel in 0 until channels) out.putFloat(output[channel])
        }
        buffer.position(buffer.position() + frames * frameBytes)
        out.flip()
        return out
    }

    override fun playToEndOfStream() {
        val waiting = pending
        if (waiting != null) {
            if (super.handleBuffer(waiting, pendingPtsUs, pendingAccessUnits)) pending = null
        }
        super.playToEndOfStream()
    }

    override fun hasPendingData(): Boolean = pending != null || super.hasPendingData()

    override fun isEnded(): Boolean = pending == null && super.isEnded()

    override fun flush() {
        pending = null
        processor?.reset()
        super.flush()
    }

    override fun reset() {
        pending = null
        processor?.reset()
        super.reset()
    }
}

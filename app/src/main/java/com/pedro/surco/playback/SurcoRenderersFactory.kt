package com.pedro.surco.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink

/**
 * Fábrica de renderizadores que sustituye el sumidero de audio por [EqualizerAudioSink]
 * manteniendo la decodificación estándar de Media3 (MediaCodec para FLAC, MP3, AAC, etc.).
 * La cadena interna de [DefaultAudioSink] conserva Sonic (velocidad y tono) y el salto de
 * silencios, que actúan después del DSP.
 */
@OptIn(UnstableApi::class)
class SurcoRenderersFactory(
    context: Context,
    private val equalizerController: EqualizerController,
    private val fxController: AudioFxController,
) : DefaultRenderersFactory(context) {

    init {
        setEnableAudioFloatOutput(true)
        setExtensionRendererMode(EXTENSION_RENDERER_MODE_OFF)
    }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink {
        val delegate = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(true)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .build()
        return EqualizerAudioSink(delegate, equalizerController, fxController)
    }
}

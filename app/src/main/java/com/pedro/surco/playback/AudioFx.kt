package com.pedro.surco.playback

import android.content.Context
import com.google.gson.Gson
import com.pedro.surco.data.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

enum class ReplayGainMode(val label: String) {
    OFF("Desactivado"),
    TRACK("Por pista"),
    ALBUM("Por álbum"),
}

data class ReplayGainSettings(
    val mode: ReplayGainMode = ReplayGainMode.OFF,
    val preampDb: Float = 0f,
    val fallbackDb: Float = 0f,
    val preventClipping: Boolean = true,
)

const val RG_PREAMP_MIN_DB = -12f
const val RG_PREAMP_MAX_DB = 12f
const val RG_FALLBACK_MIN_DB = -12f
const val RG_FALLBACK_MAX_DB = 12f

data class AppliedReplayGain(
    val trackId: String,
    val source: String,
    val tagGainDb: Float?,
    val preampDb: Float,
    val requestedGainDb: Float,
    val appliedGainDb: Float,
    val peak: Float?,
    val limitedByPeak: Boolean,
    val usedFallback: Boolean,
) {
    val summary: String
        get() = buildString {
            append("Origen: ").append(source)
            append(" · Ganancia pedida ").append(formatGainDb(requestedGainDb))
            append(" · Aplicada ").append(formatGainDb(appliedGainDb))
            if (limitedByPeak) append(" (limitada por el pico ").append(formatPeak(peak)).append(")")
            else if (peak != null) append(" · Pico ").append(formatPeak(peak))
        }
}

fun formatGainDb(value: Float): String {
    val rounded = (value * 10f).roundToInt() / 10f
    val v = if (abs(rounded) < 0.05f) 0f else rounded
    val sign = if (v > 0f) "+" else if (v < 0f) "−" else ""
    return String.format(Locale.US, "%s%.1f dB", sign, abs(v))
}

private fun formatPeak(peak: Float?): String = if (peak == null) "—" else String.format(Locale.US, "%.2f", peak)

/**
 * Cálculo puro de la ganancia ReplayGain (escala 2.0, referencia −18 LUFS): elige la etiqueta
 * de pista o de álbum, suma el preamp y, si hay pico, recorta la ganancia para no saturar.
 */
object ReplayGainCalculator {

    fun gainFromTag(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        return Regex("([+-]?\\d+(?:[.,]\\d+)?)\\s*db", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.get(1)?.replace(',', '.')?.toFloatOrNull()
    }

    fun peakFromTag(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        return raw.trim().replace(',', '.').toFloatOrNull()?.takeIf { it > 0f }
    }

    fun compute(track: Track?, settings: ReplayGainSettings): AppliedReplayGain? {
        if (track == null || settings.mode == ReplayGainMode.OFF) return null
        val albumMode = settings.mode == ReplayGainMode.ALBUM
        val trackGain = track.replayGainTrackDb
        val albumGain = track.replayGainAlbumDb
        val tagGain: Float?
        val source: String
        if (albumMode && albumGain != null) {
            tagGain = albumGain
            source = "Etiqueta de álbum"
        } else if (trackGain != null) {
            tagGain = trackGain
            source = if (albumMode) "Etiqueta de pista (sin ganancia de álbum)" else "Etiqueta de pista"
        } else {
            tagGain = null
            source = "Sin etiqueta (ganancia de respaldo)"
        }
        val trackPeak = track.replayGainTrackPeak
        val albumPeak = track.replayGainAlbumPeak
        val peak = when {
            albumMode && albumGain != null && albumPeak != null -> albumPeak
            trackPeak != null -> trackPeak
            else -> albumPeak
        }
        val preamp = settings.preampDb.finiteClamped(RG_PREAMP_MIN_DB, RG_PREAMP_MAX_DB)
        val fallback = settings.fallbackDb.finiteClamped(RG_FALLBACK_MIN_DB, RG_FALLBACK_MAX_DB)
        val base = (tagGain?.takeIf { it.isFinite() } ?: fallback).coerceIn(-30f, 30f)
        val requested = base + preamp
        var applied = requested
        var limited = false
        if (settings.preventClipping && peak != null && peak.isFinite() && peak > 0f) {
            val ceiling = (-20.0 * log10(peak.toDouble())).toFloat()
            if (applied > ceiling) {
                applied = ceiling
                limited = true
            }
        }
        return AppliedReplayGain(
            trackId = track.id,
            source = source,
            tagGainDb = tagGain,
            preampDb = preamp,
            requestedGainDb = requested,
            appliedGainDb = applied,
            peak = peak,
            limitedByPeak = limited,
            usedFallback = tagGain == null,
        )
    }
}

data class FxSettings(
    val crossfeed: Boolean = false,
    val crossfeedLevel: Float = 0.3f,
    val mono: Boolean = false,
    val balance: Float = 0f,
    val revision: Long = 0L,
)

private data class FxBackup(
    val replayGain: ReplayGainSettings = ReplayGainSettings(),
    val fx: FxSettings = FxSettings(),
)

/**
 * Estado de los efectos que acompañan al ecualizador: ReplayGain, crossfeed, mono y balance.
 * El hilo de audio lee las propiedades `audio*` sin bloquearse; la UI observa los StateFlow.
 */
class AudioFxController(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("surco_audio_fx", Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _replayGain = MutableStateFlow(loadReplayGain())
    val replayGain: StateFlow<ReplayGainSettings> = _replayGain.asStateFlow()

    private val _fx = MutableStateFlow(loadFx())
    val fx: StateFlow<FxSettings> = _fx.asStateFlow()

    private val _applied = MutableStateFlow<AppliedReplayGain?>(null)
    val applied: StateFlow<AppliedReplayGain?> = _applied.asStateFlow()

    @Volatile
    private var snapshotRg: ReplayGainSettings = _replayGain.value

    @Volatile
    private var snapshotFx: FxSettings = _fx.value

    @Volatile
    private var currentTrack: Track? = null

    @Volatile
    private var gainLinear: Float = 1f

    @Volatile
    private var audioRevision: Long = 0L

    val audioReplayGain: ReplayGainSettings get() = snapshotRg
    val audioFx: FxSettings get() = snapshotFx
    val audioGainLinear: Float get() = gainLinear
    val audioRevisionValue: Long get() = audioRevision

    @Synchronized
    fun selectTrack(track: Track?) {
        if (currentTrack?.id == track?.id && currentTrack?.replayGainTrackDb == track?.replayGainTrackDb &&
            currentTrack?.replayGainAlbumDb == track?.replayGainAlbumDb && currentTrack?.replayGainTrackPeak == track?.replayGainTrackPeak &&
            currentTrack?.replayGainAlbumPeak == track?.replayGainAlbumPeak
        ) {
            return
        }
        currentTrack = track
        recomputeLocked()
    }

    @Synchronized
    fun setMode(mode: ReplayGainMode) {
        if (snapshotRg.mode == mode) return
        applyReplayGain(snapshotRg.copy(mode = mode))
    }

    @Synchronized
    fun setPreamp(db: Float) {
        if (!db.isFinite()) return
        val rounded = (db * 2f).roundToInt() / 2f
        val clean = rounded.coerceIn(RG_PREAMP_MIN_DB, RG_PREAMP_MAX_DB)
        if (snapshotRg.preampDb == clean) return
        applyReplayGain(snapshotRg.copy(preampDb = clean))
    }

    @Synchronized
    fun setFallback(db: Float) {
        if (!db.isFinite()) return
        val rounded = (db * 2f).roundToInt() / 2f
        val clean = rounded.coerceIn(RG_FALLBACK_MIN_DB, RG_FALLBACK_MAX_DB)
        if (snapshotRg.fallbackDb == clean) return
        applyReplayGain(snapshotRg.copy(fallbackDb = clean))
    }

    @Synchronized
    fun setPreventClipping(enabled: Boolean) {
        if (snapshotRg.preventClipping == enabled) return
        applyReplayGain(snapshotRg.copy(preventClipping = enabled))
    }

    private fun applyReplayGain(next: ReplayGainSettings) {
        snapshotRg = next
        _replayGain.value = next
        prefs.edit()
            .putString(KEY_RG_MODE, next.mode.name)
            .putFloat(KEY_RG_PREAMP, next.preampDb)
            .putFloat(KEY_RG_FALLBACK, next.fallbackDb)
            .putBoolean(KEY_RG_PREVENT_CLIPPING, next.preventClipping)
            .apply()
        recomputeLocked()
    }

    private fun recomputeLocked() {
        val applied = ReplayGainCalculator.compute(currentTrack, snapshotRg)
        _applied.value = applied
        gainLinear = if (applied == null) 1f
        else 10.0.pow(applied.appliedGainDb / 20.0).toFloat().coerceIn(0.0f, 8f)
        audioRevision++
    }

    @Synchronized
    fun setCrossfeed(enabled: Boolean) {
        if (snapshotFx.crossfeed == enabled) return
        applyFx(snapshotFx.copy(crossfeed = enabled))
    }

    @Synchronized
    fun setCrossfeedLevel(level: Float) {
        if (!level.isFinite()) return
        val clean = (level.coerceIn(0f, 1f) * 20f).roundToInt() / 20f
        if (snapshotFx.crossfeedLevel == clean) return
        applyFx(snapshotFx.copy(crossfeedLevel = clean))
    }

    @Synchronized
    fun setMono(enabled: Boolean) {
        if (snapshotFx.mono == enabled) return
        applyFx(snapshotFx.copy(mono = enabled))
    }

    @Synchronized
    fun setBalance(balance: Float) {
        if (!balance.isFinite()) return
        val clean = (balance.coerceIn(-1f, 1f) * 20f).roundToInt() / 20f
        if (snapshotFx.balance == clean) return
        applyFx(snapshotFx.copy(balance = clean))
    }

    private fun applyFx(next: FxSettings) {
        val withRevision = next.copy(revision = snapshotFx.revision + 1)
        snapshotFx = withRevision
        _fx.value = withRevision
        prefs.edit()
            .putBoolean(KEY_CROSSFEED, withRevision.crossfeed)
            .putFloat(KEY_CROSSFEED_LEVEL, withRevision.crossfeedLevel)
            .putBoolean(KEY_MONO, withRevision.mono)
            .putFloat(KEY_BALANCE, withRevision.balance)
            .apply()
        audioRevision++
    }

    @Synchronized
    fun exportState(): String = gson.toJson(FxBackup(_replayGain.value, _fx.value.copy(revision = 0L)))

    /** Fase de validación de la restauración: parsea sin tocar el estado actual. */
    @Synchronized
    fun canImportState(json: String): Boolean =
        runCatching { gson.fromJson(json, FxBackup::class.java) != null }.getOrDefault(false)

    @Synchronized
    fun importState(json: String): Boolean = runCatching {
        val backup = gson.fromJson(json, FxBackup::class.java) ?: return false
        // Gson no llama al constructor: los bloques pueden faltar y los Float pueden ser NaN.
        val rawRg: ReplayGainSettings? = backup.replayGain
        val rawFx: FxSettings? = backup.fx
        val mode: ReplayGainMode? = rawRg?.mode
        val rawPreamp: Float? = rawRg?.preampDb
        val rawFallback: Float? = rawRg?.fallbackDb
        val rawLevel: Float? = rawFx?.crossfeedLevel
        val rawBalance: Float? = rawFx?.balance
        val rg = ReplayGainSettings(
            mode = mode ?: ReplayGainMode.OFF,
            preampDb = (rawPreamp ?: 0f).finiteClamped(RG_PREAMP_MIN_DB, RG_PREAMP_MAX_DB),
            fallbackDb = (rawFallback ?: 0f).finiteClamped(RG_FALLBACK_MIN_DB, RG_FALLBACK_MAX_DB),
            preventClipping = rawRg?.preventClipping ?: true,
        )
        val fx = FxSettings(
            crossfeed = rawFx?.crossfeed ?: false,
            crossfeedLevel = (rawLevel ?: 0.3f).finiteClamped(0f, 1f, 0.3f),
            mono = rawFx?.mono ?: false,
            balance = (rawBalance ?: 0f).finiteClamped(-1f, 1f),
            revision = snapshotFx.revision + 1,
        )
        snapshotRg = rg
        snapshotFx = fx
        _replayGain.value = rg
        _fx.value = fx
        prefs.edit()
            .putString(KEY_RG_MODE, rg.mode.name)
            .putFloat(KEY_RG_PREAMP, rg.preampDb)
            .putFloat(KEY_RG_FALLBACK, rg.fallbackDb)
            .putBoolean(KEY_RG_PREVENT_CLIPPING, rg.preventClipping)
            .putBoolean(KEY_CROSSFEED, fx.crossfeed)
            .putFloat(KEY_CROSSFEED_LEVEL, fx.crossfeedLevel)
            .putBoolean(KEY_MONO, fx.mono)
            .putFloat(KEY_BALANCE, fx.balance)
            .apply()
        recomputeLocked()
        true
    }.getOrDefault(false)

    private fun loadReplayGain(): ReplayGainSettings {
        val mode = runCatching {
            ReplayGainMode.valueOf(prefs.getString(KEY_RG_MODE, ReplayGainMode.OFF.name) ?: ReplayGainMode.OFF.name)
        }.getOrDefault(ReplayGainMode.OFF)
        return ReplayGainSettings(
            mode = mode,
            preampDb = prefs.getFloat(KEY_RG_PREAMP, 0f).finiteClamped(RG_PREAMP_MIN_DB, RG_PREAMP_MAX_DB),
            fallbackDb = prefs.getFloat(KEY_RG_FALLBACK, 0f).finiteClamped(RG_FALLBACK_MIN_DB, RG_FALLBACK_MAX_DB),
            preventClipping = prefs.getBoolean(KEY_RG_PREVENT_CLIPPING, true),
        )
    }

    private fun loadFx(): FxSettings = FxSettings(
        crossfeed = prefs.getBoolean(KEY_CROSSFEED, false),
        crossfeedLevel = prefs.getFloat(KEY_CROSSFEED_LEVEL, 0.3f).finiteClamped(0f, 1f, 0.3f),
        mono = prefs.getBoolean(KEY_MONO, false),
        balance = prefs.getFloat(KEY_BALANCE, 0f).finiteClamped(-1f, 1f),
        revision = 0L,
    )

    companion object {
        private const val KEY_RG_MODE = "rg_mode"
        private const val KEY_RG_PREAMP = "rg_preamp_db"
        private const val KEY_RG_FALLBACK = "rg_fallback_db"
        private const val KEY_RG_PREVENT_CLIPPING = "rg_prevent_clipping"
        private const val KEY_CROSSFEED = "crossfeed"
        private const val KEY_CROSSFEED_LEVEL = "crossfeed_level"
        private const val KEY_MONO = "mono"
        private const val KEY_BALANCE = "balance"
    }
}

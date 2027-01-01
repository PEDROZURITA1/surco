package com.pedro.surco.data

import android.content.Context
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** Ajustes de reproducción y de interfaz que no dependen del ecualizador ni del scrobbling. */
data class AppSettings(
    val skipSilence: Boolean = false,
    val fadeMs: Int = 0,
    val speed: Float = 1f,
    val pitchSemitones: Float = 0f,
    val headsetClicks: Boolean = false,
    val lyricsOffsetMs: Int = 0,
    val lyricsInNotification: Boolean = true,
    val amoled: Boolean = false,
    val uiScale: Float = 1f,
    val visualizer: Boolean = false,
    val autoRescan: Boolean = true,
    val scrobbleBroadcast: Boolean = false,
)

private data class SettingsBackup(
    val settings: AppSettings = AppSettings(),
    val musicFolder: String? = null,
)

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("surco_settings", Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _preferredOutputId = MutableStateFlow(prefs.getInt(KEY_OUTPUT_DEVICE, AUTO_OUTPUT_ID))
    val preferredOutputId: StateFlow<Int> = _preferredOutputId.asStateFlow()

    fun setPreferredOutputId(id: Int) {
        prefs.edit().putInt(KEY_OUTPUT_DEVICE, id).apply()
        _preferredOutputId.value = id
    }

    /** Carpeta raíz desde la que se escanea la música. `null` significa todo el almacenamiento. */
    private val _musicFolder = MutableStateFlow(
        prefs.getString(KEY_MUSIC_FOLDER, null)?.trim()?.takeIf { it.isNotEmpty() }
    )
    val musicFolder: StateFlow<String?> = _musicFolder.asStateFlow()

    fun setMusicFolder(path: String?) {
        val clean = path?.trim()?.takeIf { it.isNotEmpty() }
        if (clean == null) {
            prefs.edit().remove(KEY_MUSIC_FOLDER).apply()
        } else {
            prefs.edit().putString(KEY_MUSIC_FOLDER, clean).apply()
        }
        _musicFolder.value = clean
    }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val current: AppSettings get() = _settings.value

    private fun update(transform: (AppSettings) -> AppSettings) {
        val old = _settings.value
        val next = transform(old)
        if (next == old) return
        _settings.value = next
        persistSettings(next)
    }

    fun setSkipSilence(value: Boolean) = update { it.copy(skipSilence = value) }
    fun setFadeMs(value: Int) = update { it.copy(fadeMs = value.coerceIn(0, 12_000)) }
    fun setSpeed(value: Float) {
        if (value.isFinite()) update { it.copy(speed = value.coerceIn(0.5f, 2.0f)) }
    }
    fun setPitchSemitones(value: Float) {
        if (value.isFinite()) update { it.copy(pitchSemitones = value.coerceIn(-12f, 12f)) }
    }
    fun resetPlaybackTuning() = update { it.copy(speed = 1f, pitchSemitones = 0f) }
    fun setHeadsetClicks(value: Boolean) = update { it.copy(headsetClicks = value) }
    fun setLyricsOffsetMs(value: Int) {
        val snapped = ((value + 125) / 250) * 250
        update { it.copy(lyricsOffsetMs = snapped.coerceIn(-10_000, 10_000)) }
    }
    fun setLyricsInNotification(value: Boolean) = update { it.copy(lyricsInNotification = value) }
    fun setAmoled(value: Boolean) = update { it.copy(amoled = value) }
    fun setUiScale(value: Float) {
        if (!value.isFinite()) return
        val snapped = (value * 20f).toInt() / 20f
        update { it.copy(uiScale = snapped.coerceIn(0.85f, 1.3f)) }
    }
    fun setVisualizer(value: Boolean) = update { it.copy(visualizer = value) }
    fun setAutoRescan(value: Boolean) = update { it.copy(autoRescan = value) }
    fun setScrobbleBroadcast(value: Boolean) = update { it.copy(scrobbleBroadcast = value) }

    fun exportState(): String = gson.toJson(SettingsBackup(_settings.value, _musicFolder.value))

    /** Fase de validación de la restauración: parsea sin tocar los ajustes actuales. */
    fun canImportState(json: String): Boolean = runCatching {
        val backup = gson.fromJson(json, SettingsBackup::class.java) ?: return false
        backup.settings != null
    }.getOrDefault(false)

    fun importState(json: String): Boolean = runCatching {
        val backup = gson.fromJson(json, SettingsBackup::class.java) ?: return false
        val loaded: AppSettings? = backup.settings
        if (loaded == null) return false
        val clean = AppSettings(
            skipSilence = loaded.skipSilence,
            fadeMs = loaded.fadeMs.coerceIn(0, 12_000),
            speed = loaded.speed.finiteClamped(0.5f, 2.0f, 1f),
            pitchSemitones = loaded.pitchSemitones.finiteClamped(-12f, 12f, 0f),
            headsetClicks = loaded.headsetClicks,
            lyricsOffsetMs = loaded.lyricsOffsetMs.coerceIn(-10_000, 10_000),
            lyricsInNotification = loaded.lyricsInNotification,
            amoled = loaded.amoled,
            uiScale = loaded.uiScale.finiteClamped(0.85f, 1.3f, 1f),
            visualizer = loaded.visualizer,
            autoRescan = loaded.autoRescan,
            scrobbleBroadcast = loaded.scrobbleBroadcast,
        )
        _settings.value = clean
        persistSettings(clean)
        // La carpeta de la copia solo se aplica si existe en este dispositivo; si no, se conserva la actual.
        val currentFolder = _musicFolder.value
        val backupFolder = backup.musicFolder?.trim()?.takeIf { it.isNotEmpty() }
        val targetFolder = when {
            backupFolder == null -> null
            runCatching { File(backupFolder).let { it.isDirectory && it.canRead() } }.getOrDefault(false) -> backupFolder
            else -> currentFolder
        }
        setMusicFolder(targetFolder)
        true
    }.getOrDefault(false)

    private fun loadSettings(): AppSettings = AppSettings(
        skipSilence = prefs.getBoolean(KEY_SKIP_SILENCE, false),
        fadeMs = prefs.getInt(KEY_FADE_MS, 0).coerceIn(0, 12_000),
        speed = prefs.getFloat(KEY_SPEED, 1f).finiteClamped(0.5f, 2.0f, 1f),
        pitchSemitones = prefs.getFloat(KEY_PITCH, 0f).finiteClamped(-12f, 12f, 0f),
        headsetClicks = prefs.getBoolean(KEY_HEADSET_CLICKS, false),
        lyricsOffsetMs = prefs.getInt(KEY_LYRICS_OFFSET, 0).coerceIn(-10_000, 10_000),
        lyricsInNotification = prefs.getBoolean(KEY_LYRICS_NOTIFICATION, true),
        amoled = prefs.getBoolean(KEY_AMOLED, false),
        uiScale = prefs.getFloat(KEY_UI_SCALE, 1f).finiteClamped(0.85f, 1.3f, 1f),
        visualizer = prefs.getBoolean(KEY_VISUALIZER, false),
        autoRescan = prefs.getBoolean(KEY_AUTO_RESCAN, true),
        // Desactivado en instalaciones nuevas; si el usuario ya guardó su preferencia se respeta.
        scrobbleBroadcast = if (prefs.contains(KEY_SCROBBLE_BROADCAST)) {
            prefs.getBoolean(KEY_SCROBBLE_BROADCAST, false)
        } else {
            false
        },
    )

    private fun persistSettings(s: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_SKIP_SILENCE, s.skipSilence)
            .putInt(KEY_FADE_MS, s.fadeMs)
            .putFloat(KEY_SPEED, s.speed)
            .putFloat(KEY_PITCH, s.pitchSemitones)
            .putBoolean(KEY_HEADSET_CLICKS, s.headsetClicks)
            .putInt(KEY_LYRICS_OFFSET, s.lyricsOffsetMs)
            .putBoolean(KEY_LYRICS_NOTIFICATION, s.lyricsInNotification)
            .putBoolean(KEY_AMOLED, s.amoled)
            .putFloat(KEY_UI_SCALE, s.uiScale)
            .putBoolean(KEY_VISUALIZER, s.visualizer)
            .putBoolean(KEY_AUTO_RESCAN, s.autoRescan)
            .putBoolean(KEY_SCROBBLE_BROADCAST, s.scrobbleBroadcast)
            .apply()
    }

    companion object {
        const val AUTO_OUTPUT_ID = -1
        private const val KEY_OUTPUT_DEVICE = "preferred_output_device_id"
        private const val KEY_MUSIC_FOLDER = "music_folder_path"
        private const val KEY_SKIP_SILENCE = "skip_silence"
        private const val KEY_FADE_MS = "fade_ms"
        private const val KEY_SPEED = "playback_speed"
        private const val KEY_PITCH = "pitch_semitones"
        private const val KEY_HEADSET_CLICKS = "headset_clicks"
        private const val KEY_LYRICS_OFFSET = "lyrics_offset_ms"
        private const val KEY_LYRICS_NOTIFICATION = "lyrics_in_notification"
        private const val KEY_AMOLED = "amoled"
        private const val KEY_UI_SCALE = "ui_scale"
        private const val KEY_VISUALIZER = "visualizer"
        private const val KEY_AUTO_RESCAN = "auto_rescan"
        private const val KEY_SCROBBLE_BROADCAST = "scrobble_broadcast"
    }
}

private fun Float.finiteClamped(min: Float, max: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(min, max) else fallback

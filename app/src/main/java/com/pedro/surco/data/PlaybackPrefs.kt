package com.pedro.surco.data

import android.content.Context
import androidx.media3.common.Player
import com.google.gson.Gson

data class SavedPlayback(
    val queueIds: List<String> = emptyList(),
    val index: Int = 0,
    val positionMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val sourceLabel: String? = null,
    val currentTitle: String = "",
    val currentArtist: String = "",
    val artPath: String? = null,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
)

class PlaybackPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("surco_playback", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun load(): SavedPlayback {
        val rawQueue = prefs.getString(KEY_QUEUE_IDS, null)
        val queue: List<String> = if (rawQueue.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { gson.fromJson(rawQueue, Array<String>::class.java)?.toList().orEmpty() }.getOrDefault(emptyList())
        }
        return SavedPlayback(
            queueIds = queue,
            index = prefs.getInt(KEY_INDEX, 0),
            positionMs = prefs.getLong(KEY_POSITION, 0L),
            shuffle = prefs.getBoolean(KEY_SHUFFLE, false),
            repeatMode = prefs.getInt(KEY_REPEAT, Player.REPEAT_MODE_OFF),
            sourceLabel = prefs.getString(KEY_SOURCE_LABEL, null),
            currentTitle = prefs.getString(KEY_TITLE, "").orEmpty(),
            currentArtist = prefs.getString(KEY_ARTIST, "").orEmpty(),
            artPath = prefs.getString(KEY_ART, null),
            isPlaying = prefs.getBoolean(KEY_IS_PLAYING, false),
            durationMs = prefs.getLong(KEY_DURATION, 0L),
        )
    }

    fun saveQueue(state: SavedPlayback) {
        prefs.edit()
            .putString(KEY_QUEUE_IDS, gson.toJson(state.queueIds))
            .putInt(KEY_INDEX, state.index)
            .putLong(KEY_POSITION, state.positionMs)
            .putBoolean(KEY_SHUFFLE, state.shuffle)
            .putInt(KEY_REPEAT, state.repeatMode)
            .putString(KEY_SOURCE_LABEL, state.sourceLabel)
            .putString(KEY_TITLE, state.currentTitle)
            .putString(KEY_ARTIST, state.currentArtist)
            .putString(KEY_ART, state.artPath)
            .putBoolean(KEY_IS_PLAYING, state.isPlaying)
            .putLong(KEY_DURATION, state.durationMs)
            .apply()
    }

    fun saveProgress(index: Int, positionMs: Long, isPlaying: Boolean, durationMs: Long) {
        prefs.edit()
            .putInt(KEY_INDEX, index)
            .putLong(KEY_POSITION, positionMs)
            .putBoolean(KEY_IS_PLAYING, isPlaying)
            .putLong(KEY_DURATION, durationMs)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_QUEUE_IDS = "queue_ids"
        private const val KEY_INDEX = "index"
        private const val KEY_POSITION = "position_ms"
        private const val KEY_SHUFFLE = "shuffle"
        private const val KEY_REPEAT = "repeat_mode"
        private const val KEY_SOURCE_LABEL = "source_label"
        private const val KEY_TITLE = "current_title"
        private const val KEY_ARTIST = "current_artist"
        private const val KEY_ART = "art_path"
        private const val KEY_IS_PLAYING = "is_playing"
        private const val KEY_DURATION = "duration_ms"
    }
}

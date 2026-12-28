package com.pedro.surco.data

import java.io.File
import java.util.Locale

data class Track(
    val id: String = "",
    val path: String = "",
    val fileName: String = "",
    val folderPath: String = "",
    val folderName: String = "",
    val title: String = "",
    val artist: String = "Artista desconocido",
    val albumArtist: String = "",
    val album: String = "Sin álbum",
    val trackNumber: Int? = null,
    val totalTracks: Int? = null,
    val discNumber: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val composer: String? = null,
    val comment: String? = null,
    val durationMs: Long = 0L,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val bitsPerSample: Int? = null,
    val channels: Int? = null,
    val format: String = "FLAC",
    val sizeBytes: Long = 0L,
    val modifiedMs: Long = 0L,
    val artPath: String? = null,
    val embeddedLyrics: String? = null,
    val hasLyrics: Boolean = false,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val replayGainTrackPeak: Float? = null,
    val replayGainAlbumPeak: Float? = null,
    /** Inicio y fin (relativos al archivo de audio) cuando la pista sale de una hoja CUE. */
    val clipStartMs: Long? = null,
    val clipEndMs: Long? = null,
    val cueSheet: String? = null,
) {
    val isFlac: Boolean get() = format.equals("FLAC", ignoreCase = true)
    val isCueTrack: Boolean get() = clipStartMs != null
    val canEditTags: Boolean get() = isFlac && !isCueTrack
    val isHiRes: Boolean get() = (bitsPerSample ?: 0) > 16 || (sampleRateHz ?: 0) > 48000

    /** Ejemplo: «FLAC · 24 bits / 96 kHz». */
    val qualityLabel: String
        get() = buildList {
            if (format.isNotBlank()) add(format)
            val bits = bitsPerSample
            val rate = sampleRateHz
            if (bits != null && rate != null) {
                add("$bits bits / ${formatSampleRate(rate)}")
            } else if (bits != null) {
                add("$bits bits")
            } else if (rate != null) {
                add(formatSampleRate(rate))
            }
        }.joinToString(" · ")

    /** Ejemplo: «FLAC 24/96» para espacios cortos. */
    val compactQualityLabel: String
        get() = buildString {
            append(format)
            val bits = bitsPerSample
            val rate = sampleRateHz
            if (bits != null && rate != null) {
                append(' ')
                append(bits)
                append('/')
                append(formatSampleRateNumber(rate))
            }
        }

    val fileExists: Boolean get() = path.isNotEmpty() && File(path).isFile
}

data class Album(
    val key: String,
    val title: String,
    val artist: String,
    val albumArtist: String,
    val year: Int?,
    val artPath: String?,
    val tracks: List<Track>,
) {
    val durationMs: Long get() = tracks.sumOf { it.durationMs }
    val hasHiRes: Boolean get() = tracks.any { it.isHiRes }
    val allFlac: Boolean get() = tracks.isNotEmpty() && tracks.all { it.isFlac }
}

data class Artist(
    val name: String,
    val tracks: List<Track>,
    val albums: List<Album>,
    val artPath: String?,
) {
    val albumCount: Int get() = albums.count { it.title != UNKNOWN_ALBUM }.let { if (it == 0 && albums.isNotEmpty()) albums.size else it }
}

data class FolderInfo(
    val path: String,
    val name: String,
    val tracks: List<Track>,
    val artPath: String?,
)

data class Playlist(
    val id: String,
    val name: String,
    val trackIds: List<String> = emptyList(),
    val createdAt: Long = 0L,
)

data class SavedQueue(
    val id: String,
    val name: String,
    val trackIds: List<String> = emptyList(),
    val index: Int = 0,
    val positionMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = 0,
    val savedAt: Long = 0L,
)

data class PlayHistoryEntry(
    val trackId: String,
    val playedAtMs: Long,
)

enum class SmartField(val label: String, val numeric: Boolean = false, val boolean: Boolean = false) {
    TITLE("Título"),
    ARTIST("Artista"),
    ALBUM("Álbum"),
    GENRE("Género"),
    FORMAT("Formato"),
    FOLDER("Carpeta"),
    YEAR("Año", numeric = true),
    RATING("Calificación", numeric = true),
    PLAY_COUNT("Reproducciones", numeric = true),
    DURATION_MIN("Duración (min)", numeric = true),
    FAVORITE("Favorito", boolean = true),
    HIRES("Alta resolución", boolean = true),
    NEVER_PLAYED("Sin reproducir", boolean = true),
}

enum class SmartOp(val label: String) {
    CONTAINS("contiene"),
    NOT_CONTAINS("no contiene"),
    EQUALS("es"),
    NOT_EQUALS("no es"),
    GREATER_EQ("es al menos"),
    LESS_EQ("es como mucho"),
}

data class SmartRule(
    val field: SmartField = SmartField.GENRE,
    val op: SmartOp = SmartOp.CONTAINS,
    val value: String = "",
)

data class SmartPlaylist(
    val id: String,
    val name: String,
    val matchAll: Boolean = true,
    val rules: List<SmartRule> = emptyList(),
    val limit: Int = 0,
    val createdAt: Long = 0L,
)

/** Mezcla automática calculada a partir de favoritos, historial y fecha de alta. */
data class Mix(
    val id: String,
    val title: String,
    val subtitle: String,
    val trackIds: List<String> = emptyList(),
)

data class LibraryUiState(
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val folders: List<FolderInfo> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val favorites: List<String> = emptyList(),
    val recentIds: List<String> = emptyList(),
    val ratings: Map<String, Int> = emptyMap(),
    val playCounts: Map<String, Int> = emptyMap(),
    val lastPlayedMs: Map<String, Long> = emptyMap(),
    val dateAddedMs: Map<String, Long> = emptyMap(),
    val smartPlaylists: List<SmartPlaylist> = emptyList(),
    val savedQueues: List<SavedQueue> = emptyList(),
    val history: List<PlayHistoryEntry> = emptyList(),
    val mixes: List<Mix> = emptyList(),
    val scanning: Boolean = false,
    val scanDone: Int = 0,
    val scanTotal: Int = 0,
    val lastScanMs: Long = 0L,
    val loaded: Boolean = false,
) {
    val isEmpty: Boolean get() = tracks.isEmpty()
    val totalDurationMs: Long get() = tracks.sumOf { it.durationMs }
    val hiResCount: Int get() = tracks.count { it.isHiRes }
    val flacCount: Int get() = tracks.count { it.isFlac }

    fun ratingOf(trackId: String): Int = ratings[trackId] ?: 0
    fun playCountOf(trackId: String): Int = playCounts[trackId] ?: 0
    fun isFavorite(trackId: String): Boolean = trackId in favorites
}

const val UNKNOWN_ALBUM = "Sin álbum"
const val UNKNOWN_ARTIST = "Artista desconocido"
const val FAVORITES_PLAYLIST_ID = "favorites"

fun formatSampleRate(rateHz: Int): String = "${formatSampleRateNumber(rateHz)} kHz"

fun formatSampleRateNumber(rateHz: Int): String {
    val khz = rateHz / 1000.0
    return if (khz % 1.0 == 0.0) khz.toInt().toString() else String.format(Locale.US, "%.1f", khz)
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.US, "%d:%02d", minutes, seconds)
}

fun formatTotalDuration(ms: Long): String {
    if (ms <= 0L) return "0 min"
    if (ms < 60_000L) {
        val seconds = ((ms + 500L) / 1000L).coerceAtLeast(1L)
        return "$seconds s"
    }
    val totalMinutes = ms / 60000
    if (totalMinutes < 60) return "$totalMinutes min"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (minutes == 0L) "$hours h" else "$hours h $minutes min"
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

fun normalizeForSearch(text: String): String {
    val decomposed = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT).trim()
}

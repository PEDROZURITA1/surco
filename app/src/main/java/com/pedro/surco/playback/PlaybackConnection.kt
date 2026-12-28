package com.pedro.surco.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.pedro.surco.SurcoApp
import com.pedro.surco.data.Track
import com.pedro.surco.data.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val connected: Boolean = false,
    val trackId: String? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val queueSize: Int = 0,
    val queueIndex: Int = 0,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val timelineVersion: Int = 0,
    val errorMessage: String? = null,
    val errorId: Long = 0L,
) {
    val hasTrack: Boolean get() = !trackId.isNullOrBlank()
    val repeatLabel: String
        get() = when (repeatMode) {
            Player.REPEAT_MODE_ONE -> "Repetir una"
            Player.REPEAT_MODE_ALL -> "Repetir todo"
            else -> "Repetir apagado"
        }
}

data class QueueItem(
    val index: Int,
    val mediaId: String,
    val title: String,
    val artist: String,
    val artPath: String?,
    val durationMs: Long,
)

enum class SleepTimerMode { OFF, MINUTES, END_OF_TRACK, END_OF_ALBUM, TRACKS }

data class SleepTimerState(
    val active: Boolean = false,
    val endsAtElapsedMs: Long = 0L,
    val endOfTrack: Boolean = false,
    val mode: SleepTimerMode = SleepTimerMode.OFF,
    val label: String = "",
    val tracks: Int = 0,
)

data class AbRepeatState(
    val startMs: Long? = null,
    val endMs: Long? = null,
    val message: String? = null,
) {
    val active: Boolean get() = startMs != null && endMs != null
}

/**
 * Puente entre la interfaz Compose y [PlaybackService] mediante un MediaController de Media3.
 * Vive en la instancia de Application, así que sobrevive a la recreación de la Activity.
 */
class PlaybackConnection(context: Context) {

    private val appContext = context.applicationContext
    private val app = appContext as SurcoApp
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _timer = MutableStateFlow(SleepTimerState())
    val timer: StateFlow<SleepTimerState> = _timer.asStateFlow()

    private val _ab = MutableStateFlow(AbRepeatState())
    val ab: StateFlow<AbRepeatState> = _ab.asStateFlow()

    private var controller: MediaController? = null
    private var timerJob: Job? = null
    private var tickerJob: Job? = null
    private var queueCache: List<QueueItem> = emptyList()
    private var errorCounter = 0L

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refresh(player)
            if (events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                )
            ) {
                rebuildQueue(player)
            }
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                // El servicio borra el bucle A-B al cambiar de pista; aquí se refleja en la UI.
                if (_ab.value != AbRepeatState()) _ab.value = AbRepeatState()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && _timer.value.active) {
                // Cualquier pausa (la del temporizador o una manual) da por terminado el temporizador.
                cancelTimerInternal()
                _timer.value = SleepTimerState()
                controller?.volume = 1f
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            errorCounter++
            _state.update { it.copy(errorMessage = describeError(error), errorId = errorCounter) }
        }
    }

    init {
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            runCatching {
                val c = future.get()
                controller = c
                c.addListener(listener)
                refresh(c)
                rebuildQueue(c)
                startTicker()
            }
        }, mainExecutor)
    }

    // ---------------------------------------------------------------------
    // Estado
    // ---------------------------------------------------------------------

    private fun refresh(p: Player) {
        val item = p.currentMediaItem
        val trackId = item?.mediaId?.takeIf { it.isNotBlank() }
        val track = trackId?.let { app.libraryRepository.findTrack(it) }
        val mediaDuration = p.duration
        val duration = if (mediaDuration != C.TIME_UNSET && mediaDuration > 0L) mediaDuration else track?.durationMs ?: 0L
        val metadata = item?.mediaMetadata
        val title = metadata?.title?.toString()?.takeIf { it.isNotBlank() } ?: track?.title.orEmpty()
        val artist = metadata?.artist?.toString()?.takeIf { it.isNotBlank() } ?: track?.artist.orEmpty()
        val album = metadata?.albumTitle?.toString()?.takeIf { it.isNotBlank() } ?: track?.album.orEmpty()
        val playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED && p.playbackState != Player.STATE_IDLE
        val buffering = p.playbackState == Player.STATE_BUFFERING && p.playWhenReady
        val position = runCatching { p.currentPosition }.getOrDefault(0L).coerceAtLeast(0L)
        _state.update {
            it.copy(
                connected = true,
                trackId = trackId,
                title = title,
                artist = artist,
                album = album,
                isPlaying = playing,
                isBuffering = buffering,
                positionMs = position,
                durationMs = duration,
                shuffle = p.shuffleModeEnabled,
                repeatMode = p.repeatMode,
                queueSize = p.mediaItemCount,
                queueIndex = p.currentMediaItemIndex.coerceAtLeast(0),
                hasNext = p.hasNextMediaItem(),
                hasPrevious = p.hasPreviousMediaItem(),
            )
        }
    }

    private fun rebuildQueue(p: Player) {
        val count = p.mediaItemCount
        val list = ArrayList<QueueItem>(count)
        for (i in 0 until count) {
            val item = p.getMediaItemAt(i)
            val metadata = item.mediaMetadata
            val track = app.libraryRepository.findTrack(item.mediaId)
            list.add(
                QueueItem(
                    index = i,
                    mediaId = item.mediaId,
                    title = metadata.title?.toString()?.takeIf { it.isNotBlank() } ?: track?.title.orEmpty(),
                    artist = metadata.artist?.toString()?.takeIf { it.isNotBlank() } ?: track?.artist.orEmpty(),
                    artPath = track?.let { app.libraryRepository.artForTrack(it) } ?: track?.artPath,
                    durationMs = track?.durationMs ?: 0L,
                )
            )
        }
        queueCache = list
        _state.update {
            it.copy(
                timelineVersion = it.timelineVersion + 1,
                queueSize = list.size,
                queueIndex = p.currentMediaItemIndex.coerceAtLeast(0),
            )
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                delay(250L)
                val c = controller ?: continue
                val pos = runCatching { c.currentPosition }.getOrNull() ?: continue
                val safe = pos.coerceAtLeast(0L)
                if (safe != _state.value.positionMs) {
                    _state.update { it.copy(positionMs = safe) }
                }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun describeError(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "No se encontró el archivo de audio."
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "Surco no tiene permiso para leer este archivo."
        PlaybackException.ERROR_CODE_DECODING_FAILED -> "No se pudo decodificar el audio de este archivo."
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> "Este formato de audio no es compatible."
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> "El archivo supera la capacidad del decodificador del dispositivo."
        else -> "No se pudo reproducir la pista."
    }

    // ---------------------------------------------------------------------
    // Reproducción
    // ---------------------------------------------------------------------

    private fun itemFor(track: Track): MediaItem =
        buildMediaItem(appContext, track.copy(artPath = app.libraryRepository.artForTrack(track)))

    fun playTracks(tracks: List<Track>, startIndex: Int = 0, startPositionMs: Long = 0L) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        val items = tracks.map { itemFor(it) }
        val index = startIndex.coerceIn(0, items.lastIndex)
        c.setMediaItems(items, index, startPositionMs.coerceAtLeast(0L))
        c.prepare()
        c.play()
    }

    /** Carga una cola guardada con su posición, mezcla y repetición. */
    fun loadQueue(
        tracks: List<Track>,
        index: Int,
        positionMs: Long,
        shuffle: Boolean,
        repeatMode: Int,
    ) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        val items = tracks.map { itemFor(it) }
        c.setMediaItems(items, index.coerceIn(0, items.lastIndex), positionMs.coerceAtLeast(0L))
        c.shuffleModeEnabled = shuffle
        c.repeatMode = repeatMode
        c.prepare()
        c.play()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        val current = _state.value
        if (current.isPlaying) {
            c.pause()
            return
        }
        if (c.mediaItemCount == 0) return
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        if (c.playbackState == Player.STATE_ENDED) {
            c.seekTo(c.currentMediaItemIndex.coerceAtLeast(0), 0L)
        }
        c.play()
    }

    fun play() {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        if (c.playbackState == Player.STATE_ENDED) {
            c.seekTo(c.currentMediaItemIndex.coerceAtLeast(0), 0L)
        }
        c.play()
    }

    fun pause() {
        controller?.pause()
    }

    fun next() {
        val c = controller ?: return
        if (c.hasNextMediaItem()) c.seekToNextMediaItem()
    }

    fun previous() {
        val c = controller ?: return
        if (c.currentPosition > 3000L) {
            c.seekTo(0L)
        } else if (c.hasPreviousMediaItem()) {
            c.seekToPreviousMediaItem()
        } else {
            c.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        val duration = _state.value.durationMs
        val clamped = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        c.seekTo(clamped)
    }

    fun seekRelative(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun playNext(track: Track) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) {
            playTracks(listOf(track), 0)
            return
        }
        val at = (c.currentMediaItemIndex + 1).coerceIn(0, c.mediaItemCount)
        c.addMediaItem(at, itemFor(track))
    }

    fun addToQueue(track: Track) {
        val c = controller ?: return
        c.addMediaItem(itemFor(track))
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
    }

    // ---------------------------------------------------------------------
    // Cola
    // ---------------------------------------------------------------------

    fun queue(): List<QueueItem> = queueCache

    fun queuePlay(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.seekTo(index, 0L)
        c.play()
    }

    fun queueRemove(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.removeMediaItem(index)
    }

    fun clearQueue() {
        val c = controller ?: return
        c.stop()
        c.clearMediaItems()
    }

    // ---------------------------------------------------------------------
    // Temporizador de apagado
    // ---------------------------------------------------------------------

    fun setSleepTimer(minutes: Int) {
        cancelTimerInternal()
        if (minutes <= 0) {
            clearTimerCommands()
            _timer.value = SleepTimerState()
            return
        }
        val totalMs = minutes * 60_000L
        val endsAt = SystemClock.elapsedRealtime() + totalMs
        _timer.value = SleepTimerState(
            active = true,
            endsAtElapsedMs = endsAt,
            endOfTrack = false,
            mode = SleepTimerMode.MINUTES,
            label = "En $minutes min",
        )
        clearTimerCommands()
        val fadeMs = minOf(TIMER_FADE_MAX_MS, totalMs / 4).coerceAtLeast(1L)
        timerJob = scope.launch {
            val start = SystemClock.elapsedRealtime()
            val fadeStart = start + totalMs - fadeMs
            while (true) {
                val now = SystemClock.elapsedRealtime()
                if (now >= start + totalMs) break
                if (now >= fadeStart) {
                    val remaining = (start + totalMs - now).coerceAtLeast(0L)
                    val volume = (remaining.toFloat() / fadeMs).coerceIn(0f, 1f)
                    controller?.volume = volume
                }
                delay(80L)
            }
            controller?.pause()
            controller?.volume = 1f
            _timer.value = SleepTimerState()
            timerJob = null
        }
    }

    fun setSleepTimerEndOfTrack() {
        cancelTimerInternal()
        _timer.value = SleepTimerState(
            active = true,
            endsAtElapsedMs = 0L,
            endOfTrack = true,
            mode = SleepTimerMode.END_OF_TRACK,
            label = "Al final de la pista",
        )
        sendPauseAtIndex(null)
        sendPauseAtEndCommand(true)
    }

    /** Pausa cuando termina el álbum de la pista actual (según el orden de la cola). */
    fun setSleepTimerEndOfAlbum() {
        val current = _state.value
        val track = current.trackId?.let { app.libraryRepository.findTrack(it) } ?: return
        val queue = queueCache
        val startIndex = current.queueIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
        var lastIndex = startIndex
        for (i in (startIndex + 1) until queue.size) {
            val next = app.libraryRepository.findTrack(queue[i].mediaId) ?: break
            if (!sameAlbum(track, next)) break
            lastIndex = i
        }
        cancelTimerInternal()
        _timer.value = SleepTimerState(
            active = true,
            endsAtElapsedMs = 0L,
            endOfTrack = false,
            mode = SleepTimerMode.END_OF_ALBUM,
            label = "Al final del álbum",
        )
        sendPauseAtEndCommand(false)
        sendPauseAtIndex(lastIndex)
    }

    /** Pausa después de escuchar [count] canciones contando la actual. */
    fun setSleepTimerTracks(count: Int) {
        if (count <= 0) return
        val current = _state.value
        if (current.queueSize == 0) return
        val stopIndex = (current.queueIndex + count - 1).coerceAtMost(current.queueSize - 1)
        cancelTimerInternal()
        _timer.value = SleepTimerState(
            active = true,
            endsAtElapsedMs = 0L,
            endOfTrack = false,
            mode = SleepTimerMode.TRACKS,
            label = "En $count canciones",
            tracks = count,
        )
        sendPauseAtEndCommand(false)
        sendPauseAtIndex(stopIndex)
    }

    fun cancelSleepTimer() {
        cancelTimerInternal()
        clearTimerCommands()
        controller?.volume = 1f
        _timer.value = SleepTimerState()
    }

    private fun sameAlbum(reference: Track, other: Track): Boolean {
        val albumA = reference.album
        val albumB = other.album
        if (albumA.isBlank() || albumA != albumB) return false
        val artistA = reference.albumArtist.ifBlank { reference.artist }
        val artistB = other.albumArtist.ifBlank { other.artist }
        return artistA.equals(artistB, ignoreCase = true)
    }

    private fun clearTimerCommands() {
        sendPauseAtEndCommand(false)
        sendPauseAtIndex(null)
    }

    private fun cancelTimerInternal() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun sendPauseAtEndCommand(enabled: Boolean) {
        val c = controller ?: return
        val args = Bundle().apply { putBoolean(PlaybackService.ARG_ENABLED, enabled) }
        runCatching {
            c.sendCustomCommand(SessionCommand(PlaybackService.CMD_PAUSE_AT_END, Bundle.EMPTY), args)
        }
    }

    private fun sendPauseAtIndex(index: Int?) {
        val c = controller ?: return
        val args = Bundle().apply { putInt(PlaybackService.ARG_INDEX, index ?: -1) }
        runCatching {
            c.sendCustomCommand(SessionCommand(PlaybackService.CMD_PAUSE_AT_INDEX, Bundle.EMPTY), args)
        }
    }

    // ---------------------------------------------------------------------
    // Repetición A-B
    // ---------------------------------------------------------------------

    fun markAbStart() {
        val pos = _state.value.positionMs
        if (_state.value.queueSize == 0) return
        val current = _ab.value
        val end = current.endMs?.takeIf { it >= pos + MIN_AB_GAP_MS }
        _ab.value = AbRepeatState(
            startMs = pos,
            endMs = end,
            message = if (end == null) {
                "Punto A en ${formatDuration(pos)}. Marca B para cerrar el bucle."
            } else {
                "Bucle de ${formatDuration(pos)} a ${formatDuration(end)}."
            },
        )
        sendAbCommand(pos, end)
    }

    fun markAbEnd() {
        val pos = _state.value.positionMs
        val start = _ab.value.startMs
        if (start == null) {
            _ab.value = _ab.value.copy(message = "Primero marca el punto A.")
            return
        }
        if (pos < start + MIN_AB_GAP_MS) {
            _ab.value = _ab.value.copy(message = "El punto B debe ir al menos 1 s después de A.")
            return
        }
        _ab.value = AbRepeatState(
            startMs = start,
            endMs = pos,
            message = "Bucle de ${formatDuration(start)} a ${formatDuration(pos)}.",
        )
        sendAbCommand(start, pos)
    }

    fun clearAb() {
        _ab.value = AbRepeatState()
        sendAbCommand(null, null)
    }

    private fun sendAbCommand(startMs: Long?, endMs: Long?) {
        val c = controller ?: return
        val args = Bundle().apply {
            putLong(PlaybackService.ARG_START_MS, startMs ?: -1L)
            putLong(PlaybackService.ARG_END_MS, endMs ?: -1L)
        }
        runCatching {
            c.sendCustomCommand(SessionCommand(PlaybackService.CMD_AB_REPEAT, Bundle.EMPTY), args)
        }
    }

    companion object {
        private const val MIN_AB_GAP_MS = 1_000L
        private const val TIMER_FADE_MAX_MS = 5_000L
    }
}

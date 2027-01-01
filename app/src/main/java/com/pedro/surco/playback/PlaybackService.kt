package com.pedro.surco.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.pedro.surco.MainActivity
import com.pedro.surco.R
import com.pedro.surco.SurcoApp
import com.pedro.surco.data.AppSettings
import com.pedro.surco.data.LyricsLoader
import com.pedro.surco.data.ParsedLyrics
import com.pedro.surco.data.SavedPlayback
import com.pedro.surco.data.SettingsStore
import com.pedro.surco.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.pow

/**
 * Servicio de reproducción con sesión de biblioteca (Android Auto, Asistente y otros
 * exploradores de Media3). Mantiene la cola, el DSP, las pausas programadas, la repetición
 * A-B, el fundido, el conteo de reproducciones, el scrobbling y la letra en la notificación.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private lateinit var app: SurcoApp
    private lateinit var player: ExoPlayer
    private var session: MediaLibrarySession? = null
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var restoring = false
    private var tickerRunning = false
    private var tickCount = 0
    private var hadStartCommand = false

    // Fundido de entrada y salida
    private var fadeRunning = false
    private var fadeInStartNs = 0L

    // Repetición A-B
    private var abStartMs: Long? = null
    private var abEndMs: Long? = null
    private var abRunning = false

    // Pausa programada: al terminar la pista de índice pauseAtIndex (fin de álbum o N pistas)
    private var pauseAtIndex: Int? = null

    // Conteo de reproducción y scrobbling (una vez por pista)
    private var countedItemId: String? = null

    // Letra en la notificación
    private var lyricsTrackId: String? = null
    private var currentLyrics: ParsedLyrics? = null

    // Clics de auriculares
    private var clickCount = 0
    private val clickRunnable = Runnable {
        val clicks = clickCount
        clickCount = 0
        when (clicks) {
            1 -> handleToggle()
            2 -> handleNext()
            3 -> handlePrevious()
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (!::player.isInitialized || !player.isPlaying) {
                tickerRunning = false
                return
            }
            tickCount++
            // La posición se guardaba cada segundo; con cada 5 basta para tolerar un cierre
            // brusco sin machacar el disco cada segundo. Al pausar, stopTicker guarda la exacta.
            if (tickCount % 5 == 0) saveProgressOnly()
            maybeRecordPlay()
            updateLyricsLine()
            if (tickCount % 2 == 0) {
                app.playbackPrefs.saveQueue(buildSavedState())
                WidgetRenderer.updateAll(this@PlaybackService)
            }
            handler.postDelayed(this, 1000L)
        }
    }

    private val fadeRunnable = object : Runnable {
        override fun run() {
            if (!::player.isInitialized) {
                fadeRunning = false
                return
            }
            val fadeMs = app.settingsStore.current.fadeMs
            if (!player.isPlaying || fadeMs <= 0) {
                fadeRunning = false
                return
            }
            var volume = 1f
            val inMs = minOf(fadeMs, FADE_IN_MAX_MS).toLong()
            if (inMs > 0L) {
                val elapsedMs = (System.nanoTime() - fadeInStartNs) / 1_000_000L
                if (elapsedMs in 0 until inMs) {
                    volume = (elapsedMs.toFloat() / inMs).coerceIn(0f, 1f)
                }
            }
            val duration = durationOrZero()
            if (duration > 0L) {
                val remaining = duration - player.currentPosition
                if (remaining in 0 until fadeMs.toLong()) {
                    val out = (remaining.toFloat() / fadeMs).coerceIn(0f, 1f)
                    if (out < volume) volume = out
                }
            }
            if (player.volume != volume) player.volume = volume
            handler.postDelayed(this, FADE_TICK_MS)
        }
    }

    private val abRunnable = object : Runnable {
        override fun run() {
            val start = abStartMs
            val end = abEndMs
            if (start == null || end == null || end <= start || !player.isPlaying) {
                abRunning = false
                return
            }
            if (player.currentPosition >= end) {
                player.seekTo(start)
            }
            handler.postDelayed(this, AB_TICK_MS)
        }
    }

    // ---------------------------------------------------------------------
    // Ciclo de vida
    // ---------------------------------------------------------------------

    override fun onCreate() {
        super.onCreate()
        app = application as SurcoApp

        createNotificationChannel()
        val provider = SurcoNotificationProvider(this, CHANNEL_ID, R.string.notification_channel_name, NOTIFICATION_ID)
        provider.setSmallIcon(R.drawable.ic_stat_surco)
        setMediaNotificationProvider(provider)

        player = ExoPlayer.Builder(this, SurcoRenderersFactory(this, app.equalizerController, app.audioFxController))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.addListener(playerListener)

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        session = MediaLibrarySession.Builder(this, player, libraryCallback)
            .setSessionActivity(sessionActivity)
            .build()

        // Cargar la biblioteca (JSON de disco) fuera del hilo principal del servicio; la
        // restauración de la cola y el resto ya se hace al volver al hilo principal.
        ioScope.launch {
            app.libraryRepository.loadIfNeeded()
            handler.post {
                if (::player.isInitialized) {
                    restoreSavedQueue()
                    selectTrackForCurrent()
                }
            }
        }

        scope.launch {
            combine(app.settingsStore.preferredOutputId, app.audioOutputManager.devices) { id, devices -> id to devices }
                .collect { (preferredId, devices) ->
                    applyPreferredOutput(preferredId)
                    val chosen = if (preferredId != SettingsStore.AUTO_OUTPUT_ID) {
                        devices.firstOrNull { it.id == preferredId } ?: devices.firstOrNull()
                    } else {
                        devices.firstOrNull()
                    }
                    app.equalizerController.setActiveOutput(chosen?.let { "${it.kind.name}:${it.name}" })
                }
        }
        scope.launch {
            app.settingsStore.settings.collect { applySettings(it) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val firstStart = !hadStartCommand
        hadStartCommand = true
        if (WidgetAuth.isWidgetAction(intent?.action)) {
            if (!WidgetAuth.isValid(this, intent)) {
                // Un Intent externo sin token no debe dejar el servicio arrancado en frío.
                if (firstStart) stopSelf(startId)
                return START_NOT_STICKY
            }
            when (intent?.action) {
                WidgetAuth.ACTION_TOGGLE -> {
                    handleWidgetCommand(startId) { handleToggle() }
                    return START_STICKY
                }
                WidgetAuth.ACTION_NEXT -> {
                    handleWidgetCommand(startId) { handleNext() }
                    return START_STICKY
                }
                WidgetAuth.ACTION_PREVIOUS -> {
                    handleWidgetCommand(startId) { handlePrevious() }
                    return START_STICKY
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun handleWidgetCommand(startId: Int, block: () -> Unit) {
        val meta = player.currentMediaItem?.mediaMetadata
        val title = meta?.title?.toString()?.takeIf { it.isNotBlank() } ?: getString(R.string.app_name)
        val artist = meta?.artist?.toString().orEmpty()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_surco)
            .setContentTitle(title)
            .setContentText(artist)
            .setOngoing(true)
            .setSilent(true)
            .build()
        runCatching {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        }
        block()
        if (player.mediaItemCount == 0 || (!player.playWhenReady && player.playbackState == Player.STATE_IDLE)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        val current = session ?: return null
        return if (isAllowedController(current, controllerInfo)) current else null
    }

    private fun isAllowedController(session: MediaSession, controller: MediaSession.ControllerInfo): Boolean =
        PlaybackControllerPolicy.isAllowed(
            ownPackage = packageName,
            packageName = controller.packageName,
            isTrusted = controller.isTrusted,
            mediaNotification = session.isMediaNotificationController(controller),
            automotive = session.isAutomotiveController(controller),
            autoCompanion = session.isAutoCompanionController(controller),
        )

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::player.isInitialized) {
            runCatching {
                app.playbackPrefs.saveQueue(buildSavedState())
            }
            LyricsNotificationBus.currentLine = null
            player.removeListener(playerListener)
            session?.release()
            session = null
            player.release()
        }
        scope.cancel()
        ioScope.cancel()
        super.onDestroy()
    }

    // ---------------------------------------------------------------------
    // Sesión de biblioteca: conexión, comandos y botones de auriculares
    // ---------------------------------------------------------------------

    private val libraryCallback = object : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            if (!isAllowedController(session, controller)) {
                return MediaSession.ConnectionResult.reject()
            }
            // Media3 solo deja enviar un comando propio si la sesión lo anuncia al
            // controlador al conectarse. Los comandos propios solo se anuncian a la app;
            // el resto recibe los comandos estándar de sesión y biblioteca.
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .apply {
                    if (PlaybackControllerPolicy.canUseAppCommands(packageName, controller.packageName)) {
                        add(SessionCommand(CMD_PAUSE_AT_END, Bundle.EMPTY))
                        add(SessionCommand(CMD_AB_REPEAT, Bundle.EMPTY))
                        add(SessionCommand(CMD_PAUSE_AT_INDEX, Bundle.EMPTY))
                    }
                }
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (!PlaybackControllerPolicy.canUseAppCommands(packageName, controller.packageName)) {
                return Futures.immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))
            }
            when (customCommand.customAction) {
                CMD_PAUSE_AT_END -> {
                    player.pauseAtEndOfMediaItems = args.getBoolean(ARG_ENABLED, false)
                    if (!player.pauseAtEndOfMediaItems) pauseAtIndex = null
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                CMD_AB_REPEAT -> {
                    val start = args.getLong(ARG_START_MS, -1L)
                    val end = args.getLong(ARG_END_MS, -1L)
                    if (start < 0L || end <= start) {
                        clearAb()
                    } else {
                        abStartMs = start
                        abEndMs = end
                        if (player.isPlaying) startAbLoop()
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                CMD_PAUSE_AT_INDEX -> {
                    val index = args.getInt(ARG_INDEX, -1)
                    pauseAtIndex = if (index >= 0) index else null
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
        }

        override fun onMediaButtonEvent(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            // Con un solo botón (auriculares con cable): un clic pausa o reanuda, dos saltan
            // a la siguiente pista y tres vuelven a la anterior.
            if (!app.settingsStore.current.headsetClicks) return super.onMediaButtonEvent(session, controller, intent)
            val event = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
            if (event == null || event.keyCode != KeyEvent.KEYCODE_HEADSETHOOK) {
                return super.onMediaButtonEvent(session, controller, intent)
            }
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                clickCount++
                handler.removeCallbacks(clickRunnable)
                handler.postDelayed(clickRunnable, MULTI_CLICK_MS)
            }
            return true
        }

        override fun onPlaybackResumption(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = libraryFuture {
            val saved = app.playbackPrefs.load()
            app.libraryRepository.loadIfNeeded()
            val tracks = app.libraryRepository.tracksByIds(saved.queueIds)
            val items = tracks.map { itemFor(it) }
            if (items.isEmpty()) {
                MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
            } else {
                val currentId = saved.queueIds.getOrNull(saved.index)
                val startIndex = tracks.indexOfFirst { it.id == currentId }.let { if (it < 0) 0 else it }
                MediaSession.MediaItemsWithStartPosition(items, startIndex, saved.positionMs.coerceAtLeast(0L))
            }
        }

        // -----------------------------------------------------------------
        // Árbol de la biblioteca para Android Auto y exploradores externos
        // -----------------------------------------------------------------

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = libraryFuture {
            app.libraryRepository.loadIfNeeded()
            LibraryResult.ofItem(folderItem(MediaTree.rootItem()), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            itemId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = libraryFuture {
            app.libraryRepository.loadIfNeeded()
            val node = MediaTree.item(itemId, app.libraryRepository.state.value)
                ?: return@libraryFuture LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            val item = if (node.trackId != null) {
                app.libraryRepository.findTrack(node.trackId)?.let { itemFor(it) }
            } else {
                folderItem(node)
            } ?: return@libraryFuture LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            LibraryResult.ofItem(item, null)
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> = libraryFuture {
            app.libraryRepository.loadIfNeeded()
            val nodes = MediaTree.children(parentId, app.libraryRepository.state.value)
            val from = page.coerceAtLeast(0) * pageSize.coerceAtLeast(0)
            val pageNodes = if (pageSize <= 0) nodes.drop(from) else nodes.drop(from).take(pageSize)
            val items = ArrayList<MediaItem>(pageNodes.size)
            for (node in pageNodes) {
                if (node.trackId != null) {
                    app.libraryRepository.findTrack(node.trackId)?.let { items.add(itemFor(it)) }
                } else {
                    items.add(folderItem(node))
                }
            }
            LibraryResult.ofItemList(items, params)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> {
            val future = SettableFuture.create<LibraryResult<Void>>()
            ioScope.launch {
                val count = runCatching {
                    app.libraryRepository.loadIfNeeded()
                    searchTrackItems(query).size
                }.getOrDefault(0)
                handler.post {
                    // Sin este aviso, el controlador externo (Asistente, Android Auto) nunca
                    // pide las páginas: onGetSearchResult no se invocaba desde fuera.
                    runCatching { session.notifySearchResultChanged(browser, query, count, params) }
                    future.set(LibraryResult.ofVoid(params))
                }
            }
            return future
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> = libraryFuture {
            app.libraryRepository.loadIfNeeded()
            val all = searchTrackItems(query)
            val from = page.coerceAtLeast(0) * pageSize.coerceAtLeast(0)
            val pageItems = if (pageSize <= 0) all.drop(from) else all.drop(from).take(pageSize)
            LibraryResult.ofItemList(pageItems, params)
        }
    }

    /** Ejecuta [block] fuera del hilo principal y entrega el resultado como future de sesión. */
    private fun <T> libraryFuture(block: () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        ioScope.launch {
            runCatching(block).onSuccess { future.set(it) }.onFailure { future.setException(it) }
        }
        return future
    }

    private fun searchTrackItems(query: String): List<MediaItem> {
        val nodes = MediaTree.search(query, app.libraryRepository.state.value, limit = 120)
        return nodes.mapNotNull { node ->
            node.trackId?.let { app.libraryRepository.findTrack(it) }?.let { itemFor(it) }
        }
    }

    private fun itemFor(track: Track): MediaItem =
        buildMediaItem(this, track.copy(artPath = app.libraryRepository.artForTrack(track)))

    private fun folderItem(node: TreeItem): MediaItem {
        val type = when (node.folder) {
            FolderKind.ALBUMS -> MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS
            FolderKind.ARTISTS -> MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS
            FolderKind.PLAYLISTS -> MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS
            FolderKind.ALBUM -> MediaMetadata.MEDIA_TYPE_ALBUM
            FolderKind.ARTIST -> MediaMetadata.MEDIA_TYPE_ARTIST
            FolderKind.PLAYLIST, FolderKind.SMART -> MediaMetadata.MEDIA_TYPE_PLAYLIST
            else -> MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(node.title)
            .setSubtitle(node.subtitle)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(type)
            .build()
        return MediaItem.Builder()
            .setMediaId(node.id)
            .setMediaMetadata(metadata)
            .build()
    }

    // ---------------------------------------------------------------------
    // Ajustes de reproducción (silencio, velocidad y tono, visualizador, fundido)
    // ---------------------------------------------------------------------

    private fun applySettings(settings: AppSettings) {
        if (player.skipSilenceEnabled != settings.skipSilence) {
            player.skipSilenceEnabled = settings.skipSilence
        }
        val pitchFactor = 2.0.pow(settings.pitchSemitones / 12.0).toFloat()
        val params = PlaybackParameters(settings.speed, pitchFactor)
        if (player.playbackParameters != params) {
            player.playbackParameters = params
        }
        SpectrumBus.enabled = settings.visualizer
        if (!settings.visualizer) SpectrumBus.clear()
        if (settings.fadeMs <= 0) {
            stopFadeLoop(restoreVolume = true)
        } else if (player.isPlaying) {
            startFadeLoop()
        }
        if (!settings.lyricsInNotification && LyricsNotificationBus.currentLine != null) {
            LyricsNotificationBus.currentLine = null
            refreshNotification()
        }
    }

    private fun startFadeLoop() {
        if (fadeRunning) return
        if (app.settingsStore.current.fadeMs <= 0) return
        fadeRunning = true
        handler.postDelayed(fadeRunnable, FADE_TICK_MS)
    }

    private fun stopFadeLoop(restoreVolume: Boolean) {
        fadeRunning = false
        handler.removeCallbacks(fadeRunnable)
        if (restoreVolume && ::player.isInitialized && player.volume != 1f) {
            player.volume = 1f
        }
    }

    private fun resetFadeIn() {
        fadeInStartNs = System.nanoTime()
    }

    private fun startAbLoop() {
        if (abRunning) return
        abRunning = true
        handler.postDelayed(abRunnable, AB_TICK_MS)
    }

    private fun stopAbLoop() {
        abRunning = false
        handler.removeCallbacks(abRunnable)
    }

    private fun clearAb() {
        abStartMs = null
        abEndMs = null
        stopAbLoop()
    }

    // ---------------------------------------------------------------------
    // Widget, notificación y letra
    // ---------------------------------------------------------------------

    private fun handleToggle() {
        if (player.mediaItemCount == 0) return
        if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(player.currentMediaItemIndex.coerceAtLeast(0), 0L)
            }
            player.play()
        }
    }

    private fun handleNext() {
        if (player.mediaItemCount == 0) return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            if (!player.playWhenReady) player.play()
        }
    }

    private fun handlePrevious() {
        if (player.mediaItemCount == 0) return
        if (player.currentPosition > 3000L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
            if (!player.playWhenReady) player.play()
        } else {
            player.seekTo(0L)
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateLyricsLine() {
        val settings = app.settingsStore.current
        if (!settings.lyricsInNotification) {
            if (LyricsNotificationBus.currentLine != null) {
                LyricsNotificationBus.currentLine = null
                refreshNotification()
            }
            return
        }
        val id = player.currentMediaItem?.mediaId ?: return
        val track = app.libraryRepository.findTrack(id) ?: return
        if (lyricsTrackId != id) {
            lyricsTrackId = id
            currentLyrics = LyricsLoader.load(track)
        }
        val parsed = currentLyrics
        val line = if (parsed != null && parsed.synced) {
            val position = player.currentPosition.coerceAtLeast(0L) + settings.lyricsOffsetMs
            parsed.lines.getOrNull(parsed.currentLineIndex(position))?.text?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        if (line != LyricsNotificationBus.currentLine) {
            LyricsNotificationBus.currentLine = line
            refreshNotification()
        }
    }

    private fun refreshNotification() {
        val s = session ?: return
        runCatching { onUpdateNotification(s, false) }
    }

    // ---------------------------------------------------------------------
    // Restauración y salida de audio
    // ---------------------------------------------------------------------

    private fun restoreSavedQueue() {
        val saved = app.playbackPrefs.load()
        if (saved.queueIds.isEmpty()) {
            app.playbackPrefs.clear()
            return
        }
        app.libraryRepository.loadIfNeeded()
        val tracks = app.libraryRepository.tracksByIds(saved.queueIds)
        if (tracks.isEmpty()) {
            app.playbackPrefs.clear()
            return
        }
        val currentId = saved.queueIds.getOrNull(saved.index)
        val startIndex = tracks.indexOfFirst { it.id == currentId }.let { if (it < 0) 0 else it }
        val items = tracks.map { itemFor(it) }
        restoring = true
        try {
            player.setMediaItems(items, startIndex, saved.positionMs.coerceAtLeast(0L))
            player.shuffleModeEnabled = saved.shuffle
            player.repeatMode = saved.repeatMode
            player.prepare()
        } finally {
            restoring = false
        }
    }

    private fun applyPreferredOutput(preferredId: Int) {
        if (preferredId == SettingsStore.AUTO_OUTPUT_ID) {
            player.setPreferredAudioDevice(null)
            return
        }
        val device = app.audioOutputManager.findSystemDevice(preferredId)
        if (device == null) {
            // El dispositivo guardado ya no está conectado: se vuelve a la salida automática.
            app.settingsStore.setPreferredOutputId(SettingsStore.AUTO_OUTPUT_ID)
            player.setPreferredAudioDevice(null)
        } else {
            player.setPreferredAudioDevice(device)
        }
    }

    // ---------------------------------------------------------------------
    // Conteo de reproducciones y difusión para scrobblers
    // ---------------------------------------------------------------------

    private fun maybeRecordPlay() {
        if (!player.playWhenReady || player.playbackState != Player.STATE_READY) return
        val id = player.currentMediaItem?.mediaId ?: return
        if (countedItemId == id) return
        val track = app.libraryRepository.findTrack(id) ?: return
        val duration = durationOrZero().let { if (it > 0L) it else track.durationMs }
        val threshold = if (duration > 0L) {
            minOf(duration / 2, MAX_RECORD_THRESHOLD_MS).coerceAtLeast(MIN_RECORD_THRESHOLD_MS)
        } else {
            DEFAULT_RECORD_THRESHOLD_MS
        }
        if (player.currentPosition >= threshold) {
            countedItemId = id
            app.libraryRepository.recordPlay(id)
            app.scrobbleRepository.onTrackPlayed(track, System.currentTimeMillis())
        }
    }

    private fun sendMusicBroadcast(action: String) {
        if (!app.settingsStore.current.scrobbleBroadcast) return
        val item = player.currentMediaItem ?: return
        val metadata = item.mediaMetadata
        val track = app.libraryRepository.findTrack(item.mediaId)
        val duration = track?.durationMs?.takeIf { it > 0L } ?: durationOrZero()
        val intent = Intent(action).apply {
            putExtra("artist", metadata.artist?.toString() ?: track?.artist.orEmpty())
            putExtra("album", metadata.albumTitle?.toString() ?: track?.album.orEmpty())
            putExtra("track", metadata.title?.toString() ?: track?.title.orEmpty())
            putExtra("duration", duration.toInt())
            putExtra("playing", player.playWhenReady && player.playbackState != Player.STATE_ENDED)
            putExtra("position", runCatching { player.currentPosition }.getOrDefault(0L).coerceAtLeast(0L).toInt())
            putExtra("id", track?.id ?: item.mediaId)
        }
        runCatching { sendBroadcast(intent) }
    }

    // ---------------------------------------------------------------------
    // Persistencia del estado
    // ---------------------------------------------------------------------

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startTicker()
                resetFadeIn()
                startFadeLoop()
                if (abStartMs != null && abEndMs != null) startAbLoop()
            } else {
                stopTicker()
                stopFadeLoop(restoreVolume = true)
                stopAbLoop()
            }
            if (restoring) return
            if (isPlaying) markCurrentRecent()
            sendMusicBroadcast(ACTION_PLAYSTATE_CHANGED)
            persistAndRefreshWidget()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            countedItemId = null
            if (restoring) return
            clearAb()
            lyricsTrackId = null
            selectTrackForCurrent()
            if (player.isPlaying) {
                resetFadeIn()
                startFadeLoop()
                markCurrentRecent()
                if (abStartMs != null && abEndMs != null) startAbLoop()
            }
            updateLyricsLine()
            persistAndRefreshWidget()
            if (mediaItem != null) {
                sendMusicBroadcast(ACTION_METACHANGED)
                sendMusicBroadcast(ACTION_PLAYSTATE_CHANGED)
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (restoring) return
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                val stopAt = pauseAtIndex
                if (stopAt != null && oldPosition.mediaItemIndex >= stopAt && player.playWhenReady) {
                    // Fin de álbum o de las N canciones programadas: se pausa al empezar la siguiente.
                    pauseAtIndex = null
                    player.pause()
                }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                // El temporizador «al final de la pista» ya hizo su trabajo.
                player.pauseAtEndOfMediaItems = false
            }
            if (!playWhenReady) {
                pauseAtIndex = null
            }
            if (restoring) return
            persistAndRefreshWidget()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (restoring) return
            if (playbackState == Player.STATE_ENDED) {
                stopTicker()
                updateLyricsLine()
                sendMusicBroadcast(ACTION_PLAYBACK_COMPLETE)
            }
            persistAndRefreshWidget()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (restoring) return
            persistAndRefreshWidget()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            if (restoring) return
            persistAndRefreshWidget()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (restoring) return
            persistAndRefreshWidget()
            // Los avisos de fuente (duración, recorte CUE, etc.) también llegan aquí y no
            // cambian la cola; solo se avisa cuando la lista de pistas cambia de verdad.
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                sendMusicBroadcast(ACTION_QUEUE_CHANGED)
            }
        }
    }

    private fun selectTrackForCurrent() {
        val id = player.currentMediaItem?.mediaId
        val track = id?.let { app.libraryRepository.findTrack(it) }
        app.audioFxController.selectTrack(track)
    }

    private fun persistAndRefreshWidget() {
        app.playbackPrefs.saveQueue(buildSavedState())
        WidgetRenderer.updateAll(this)
    }

    private fun markCurrentRecent() {
        val id = player.currentMediaItem?.mediaId
        if (!id.isNullOrBlank()) app.libraryRepository.markRecent(id)
    }

    private fun startTicker() {
        if (tickerRunning) return
        tickerRunning = true
        tickCount = 0
        handler.postDelayed(ticker, 1000L)
    }

    private fun stopTicker() {
        if (tickerRunning && ::player.isInitialized) {
            // Último guardado exacto al parar; el periódico puede ir cada 5 segundos.
            runCatching { saveProgressOnly() }
        }
        tickerRunning = false
        handler.removeCallbacks(ticker)
    }

    private fun durationOrZero(): Long {
        val d = player.duration
        if (d != C.TIME_UNSET && d > 0L) return d
        val id = player.currentMediaItem?.mediaId.orEmpty()
        return app.libraryRepository.findTrack(id)?.durationMs ?: 0L
    }

    private fun buildSavedState(): SavedPlayback {
        val count = player.mediaItemCount
        val ids = ArrayList<String>(count)
        for (i in 0 until count) {
            ids.add(player.getMediaItemAt(i).mediaId)
        }
        val media = player.currentMediaItem
        val metadata = media?.mediaMetadata
        val duration = durationOrZero()
        val position = if (count > 0) player.currentPosition.coerceAtLeast(0L) else 0L
        val playing = player.playWhenReady &&
            player.playbackState != Player.STATE_ENDED &&
            player.playbackState != Player.STATE_IDLE
        val track = media?.mediaId?.let { app.libraryRepository.findTrack(it) }
        return SavedPlayback(
            queueIds = ids,
            index = player.currentMediaItemIndex.coerceAtLeast(0),
            positionMs = position,
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            sourceLabel = null,
            currentTitle = metadata?.title?.toString() ?: track?.title.orEmpty(),
            currentArtist = metadata?.artist?.toString() ?: track?.artist.orEmpty(),
            artPath = track?.let { app.libraryRepository.artForTrack(it) } ?: track?.artPath,
            isPlaying = playing,
            durationMs = duration,
        )
    }

    private fun saveProgressOnly() {
        if (player.mediaItemCount == 0) return
        app.playbackPrefs.saveProgress(
            index = player.currentMediaItemIndex.coerceAtLeast(0),
            positionMs = player.currentPosition.coerceAtLeast(0L),
            isPlaying = player.isPlaying,
            durationMs = durationOrZero(),
        )
    }

    /** Proveedor de notificación que cambia el texto por la línea de letra cuando suena. */
    private class SurcoNotificationProvider(
        context: Context,
        channelId: String,
        channelNameRes: Int,
        notificationId: Int,
    ) : DefaultMediaNotificationProvider(
        context,
        { notificationId },
        channelId,
        channelNameRes,
    ) {
        override fun getNotificationContentText(metadata: MediaMetadata): CharSequence {
            val line = LyricsNotificationBus.currentLine
            if (!line.isNullOrBlank()) {
                val artist = metadata.artist?.toString().orEmpty().trim()
                return if (artist.isEmpty()) line else "$artist · $line"
            }
            return super.getNotificationContentText(metadata) ?: ""
        }
    }

    companion object {
        const val CHANNEL_ID = "surco_reproduccion"
        const val NOTIFICATION_ID = 4102

        const val CMD_PAUSE_AT_END = "com.pedro.surco.PAUSE_AT_END"
        const val CMD_AB_REPEAT = "com.pedro.surco.AB_REPEAT"
        const val CMD_PAUSE_AT_INDEX = "com.pedro.surco.PAUSE_AT_INDEX"
        const val ARG_ENABLED = "enabled"
        const val ARG_START_MS = "start_ms"
        const val ARG_END_MS = "end_ms"
        const val ARG_INDEX = "index"

        // Acciones estándar que escuchan los scrobblers de Android
        const val ACTION_METACHANGED = "com.android.music.metachanged"
        const val ACTION_PLAYSTATE_CHANGED = "com.android.music.playstatechanged"
        const val ACTION_PLAYBACK_COMPLETE = "com.android.music.playbackcomplete"
        const val ACTION_QUEUE_CHANGED = "com.android.music.queuechanged"

        private const val MULTI_CLICK_MS = 400L
        private const val FADE_TICK_MS = 50L
        private const val FADE_IN_MAX_MS = 1500
        private const val AB_TICK_MS = 50L
        private const val MIN_RECORD_THRESHOLD_MS = 5_000L
        private const val MAX_RECORD_THRESHOLD_MS = 240_000L
        private const val DEFAULT_RECORD_THRESHOLD_MS = 30_000L
    }
}

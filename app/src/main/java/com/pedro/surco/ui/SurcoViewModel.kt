package com.pedro.surco.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pedro.surco.BuildConfig
import com.pedro.surco.OpenRequest
import com.pedro.surco.SurcoApp
import com.pedro.surco.data.BackupManager
import com.pedro.surco.data.BackupTrackRef
import com.pedro.surco.data.FlacTagEditor
import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.data.LyricsLoader
import com.pedro.surco.data.M3u
import com.pedro.surco.data.Playlist
import com.pedro.surco.data.SavedQueue
import com.pedro.surco.data.SmartPlaylist
import com.pedro.surco.data.SmartRule
import com.pedro.surco.data.TagEdit
import com.pedro.surco.data.Track
import com.pedro.surco.hasStoragePermission
import com.pedro.surco.playback.PlaybackConnection
import com.pedro.surco.playback.PlayerUiState
import com.pedro.surco.playback.SleepTimerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface Screen {
    data object Home : Screen
    data object Library : Screen
    data object Playlists : Screen
    data object Settings : Screen
    data class AlbumDetail(val key: String) : Screen
    data class ArtistDetail(val name: String) : Screen
    data class FolderDetail(val path: String) : Screen
    data class PlaylistDetail(val id: String) : Screen
    data object Search : Screen
    data object NowPlaying : Screen
    data object Equalizer : Screen
    data object AudioOutput : Screen
    data object Downloads : Screen
    data object FolderPicker : Screen
    data class TagEditor(val trackId: String) : Screen
    data class LrcEditor(val trackId: String) : Screen
    data object Stats : Screen
    data object ScrobbleSettings : Screen
    data object Backup : Screen
    data object BatchTag : Screen
    data class SmartPlaylistEditor(val smartId: String? = null) : Screen
    data class SmartDetail(val id: String) : Screen
    data class MixDetail(val id: String) : Screen
}

fun Screen.isRootTab(): Boolean =
    this is Screen.Home || this is Screen.Library || this is Screen.Playlists || this is Screen.Settings

data class TrackMenuRequest(
    val track: Track,
    val fromPlaylistId: String? = null,
)

enum class PlaylistDialogMode { CREATE, RENAME }

data class PlaylistDialogState(
    val mode: PlaylistDialogMode,
    val playlist: Playlist? = null,
    val addTrackId: String? = null,
)

class SurcoViewModel(application: Application) : AndroidViewModel(application) {

    val app = application as SurcoApp
    val library = app.libraryRepository
    val playback: PlaybackConnection = app.playbackConnection
    val settingsStore = app.settingsStore
    val scrobbleRepository = app.scrobbleRepository

    val libraryState: StateFlow<LibraryUiState> = library.state
    val playerState: StateFlow<PlayerUiState> = playback.state
    val timerState: StateFlow<SleepTimerState> = playback.timer
    val musicFolder: StateFlow<String?> = app.settingsStore.musicFolder

    private val onboardingPrefs = application.getSharedPreferences("surco_onboarding", Context.MODE_PRIVATE)

    private val _onboardingDone = MutableStateFlow(onboardingPrefs.getBoolean(KEY_ONBOARDING_DONE, false))
    val onboardingDone: StateFlow<Boolean> = _onboardingDone.asStateFlow()

    private val _navStack = MutableStateFlow<List<Screen>>(listOf(Screen.Home))
    val navStack: StateFlow<List<Screen>> = _navStack.asStateFlow()

    private val _libraryTab = MutableStateFlow(0)
    val libraryTab: StateFlow<Int> = _libraryTab.asStateFlow()

    private val _trackMenu = MutableStateFlow<TrackMenuRequest?>(null)
    val trackMenu: StateFlow<TrackMenuRequest?> = _trackMenu.asStateFlow()

    private val _infoTrack = MutableStateFlow<Track?>(null)
    val infoTrack: StateFlow<Track?> = _infoTrack.asStateFlow()

    private val _addToPlaylistTrack = MutableStateFlow<Track?>(null)
    val addToPlaylistTrack: StateFlow<Track?> = _addToPlaylistTrack.asStateFlow()

    private val _playlistDialog = MutableStateFlow<PlaylistDialogState?>(null)
    val playlistDialog: StateFlow<PlaylistDialogState?> = _playlistDialog.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private var scanJob: Job? = null
    private var scanStartedForPermission = false
    private var pendingOpenRequest: OpenRequest? = null

    init {
        viewModelScope.launch {
            app.openRequest.filterNotNull().collect { request ->
                app.consumeOpenRequest()
                pendingOpenRequest = request
                tryHandlePendingOpen()
            }
        }
        viewModelScope.launch {
            library.state.collect {
                if (it.loaded) tryHandlePendingOpen()
            }
        }
    }

    private fun tryHandlePendingOpen() {
        val request = pendingOpenRequest ?: return
        if (!_onboardingDone.value) return
        val state = library.state.value
        when (request) {
            OpenRequest.Stats -> {
                pendingOpenRequest = null
                push(Screen.Stats)
            }
            OpenRequest.ShuffleAll -> {
                if (state.tracks.isEmpty()) return
                pendingOpenRequest = null
                selectTab(Screen.Home)
                playShuffled(state.tracks)
                toast("Reproduciendo tu biblioteca en aleatorio")
            }
            is OpenRequest.Album -> {
                if (!state.loaded) return
                pendingOpenRequest = null
                push(Screen.AlbumDetail(request.key))
            }
            is OpenRequest.Playlist -> {
                if (!state.loaded) return
                pendingOpenRequest = null
                push(Screen.PlaylistDetail(request.id))
            }
            is OpenRequest.SmartPlaylist -> {
                if (!state.loaded) return
                pendingOpenRequest = null
                push(Screen.SmartDetail(request.id))
            }
            is OpenRequest.Mix -> {
                if (!state.loaded) return
                pendingOpenRequest = null
                push(Screen.MixDetail(request.id))
            }
            is OpenRequest.Folder -> {
                if (!state.loaded) return
                pendingOpenRequest = null
                push(Screen.FolderDetail(request.path))
            }
        }
    }

    // ---------------------------------------------------------------------
    // Navegación
    // ---------------------------------------------------------------------

    fun push(screen: Screen) {
        _navStack.update { stack ->
            if (stack.lastOrNull() == screen) stack else stack + screen
        }
    }

    fun pop(): Boolean {
        val stack = _navStack.value
        if (stack.size <= 1) return false
        _navStack.value = stack.dropLast(1)
        return true
    }

    fun selectTab(screen: Screen) {
        _navStack.value = listOf(screen)
    }

    fun openLibraryTab(tab: Int) {
        _libraryTab.value = tab
        _navStack.value = listOf(Screen.Library)
    }

    fun setLibraryTab(tab: Int) {
        if (tab in 0..3) _libraryTab.value = tab
    }

    /** Quita de la pila las pantallas que coincidan con el predicado (por ejemplo, tras borrar). */
    private fun removeScreens(predicate: (Screen) -> Boolean) {
        _navStack.update { stack ->
            val filtered = stack.filterNot(predicate)
            filtered.ifEmpty { listOf(Screen.Home) }
        }
    }

    // ---------------------------------------------------------------------
    // Onboarding y permisos
    // ---------------------------------------------------------------------

    fun completeOnboarding() {
        onboardingPrefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
        _onboardingDone.value = true
        tryHandlePendingOpen()
        onPermissionStateChanged(true)
    }

    fun onPermissionStateChanged(ready: Boolean) {
        if (ready) {
            if (!scanStartedForPermission) {
                scanStartedForPermission = true
                val alreadyHasTracks = library.state.value.tracks.isNotEmpty()
                rescan(silent = alreadyHasTracks)
            }
        } else {
            scanStartedForPermission = false
        }
    }

    // ---------------------------------------------------------------------
    // Biblioteca y escaneo
    // ---------------------------------------------------------------------

    fun rescan(silent: Boolean = false, forcePaths: Set<String> = emptySet()) {
        if (scanJob?.isActive == true) return
        if (!hasStoragePermission(getApplication())) {
            if (!silent) toast("Concede acceso a archivos para escanear tu música")
            return
        }
        scanJob = viewModelScope.launch { runScan(silent, forcePaths) }
    }

    /**
     * Cambia la carpeta raíz de la biblioteca. Con `null` se vuelve a buscar en todo el
     * almacenamiento. Si hay un análisis en curso se cancela y se espera antes de empezar el nuevo.
     */
    fun setMusicFolder(path: String?) {
        val clean = path?.trim()?.takeIf { it.isNotEmpty() }
        if (clean != null && !File(clean).isDirectory) {
            toast("Esa carpeta ya no está disponible")
            return
        }
        if (!hasStoragePermission(getApplication())) {
            toast("Concede acceso a archivos para escanear tu música")
            return
        }
        val previousJob = scanJob
        scanJob = viewModelScope.launch {
            previousJob?.cancelAndJoin()
            app.settingsStore.setMusicFolder(clean)
            runScan(silent = false, forcePaths = emptySet())
        }
        toast(
            if (clean == null) "Buscando en todo el almacenamiento"
            else "Buscando música en «${File(clean).name}»"
        )
        if (_navStack.value.lastOrNull() == Screen.FolderPicker) pop()
    }

    private suspend fun runScan(silent: Boolean, forcePaths: Set<String>) {
        library.setScanning(true, 0, 0)
        val previous = library.tracksSnapshot()
        val result = try {
            app.libraryScanner.scan(previous, forcePaths = forcePaths) { done, total ->
                library.setScanProgress(done, total)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            library.setScanning(false)
            toast("No se pudo completar el escaneo")
            return
        }
        if (!result.libraryRootAvailable) {
            // La carpeta elegida no está montada o no se puede leer: no se vacía la biblioteca.
            library.setScanning(false)
            if (!silent) {
                val custom = app.settingsStore.musicFolder.value
                toast(
                    if (!custom.isNullOrBlank()) "Tu carpeta de música no está disponible ahora mismo"
                    else "No se pudo acceder al almacenamiento"
                )
            }
            return
        }
        library.applyScan(result)
        library.setScanning(false)
        val summary = if (result.totalFilesFound == 0) {
            "No se encontraron archivos de audio"
        } else {
            "${result.tracks.size} ${if (result.tracks.size == 1) "pista" else "pistas"} · +${result.added} ${if (result.added == 1) "nueva" else "nuevas"} · −${result.removed} ${if (result.removed == 1) "quitada" else "quitadas"}"
        }
        if (!silent || result.added > 0 || result.removed > 0) toast(summary)
        tryHandlePendingOpen()
    }

    // ---------------------------------------------------------------------
    // Reproducción
    // ---------------------------------------------------------------------

    fun play(tracks: List<Track>, index: Int) {
        if (tracks.isEmpty()) return
        playback.playTracks(tracks, index.coerceIn(0, tracks.lastIndex))
    }

    fun playShuffled(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        playback.playTracks(tracks.shuffled(), 0)
    }

    fun playSingle(track: Track) {
        playback.playTracks(listOf(track), 0)
    }

    fun openNowPlaying() {
        push(Screen.NowPlaying)
    }

    // ---------------------------------------------------------------------
    // Favoritos y calificaciones
    // ---------------------------------------------------------------------

    fun toggleFavorite(track: Track) {
        val nowFavorite = library.toggleFavorite(track.id)
        toast(if (nowFavorite) "Añadida a Favoritos" else "Quitada de Favoritos")
    }

    fun setRating(track: Track, rating: Int) {
        val clean = rating.coerceIn(0, 5)
        if (library.setRating(track.id, clean)) {
            toast(if (clean == 0) "Calificación borrada" else "Calificación: $clean de 5")
        }
    }

    // ---------------------------------------------------------------------
    // Menú contextual de pista
    // ---------------------------------------------------------------------

    fun openTrackMenu(track: Track, fromPlaylistId: String? = null) {
        _trackMenu.value = TrackMenuRequest(track, fromPlaylistId)
    }

    fun closeTrackMenu() {
        _trackMenu.value = null
    }

    fun openTrackInfo(track: Track) {
        _trackMenu.value = null
        _infoTrack.value = track
    }

    fun closeTrackInfo() {
        _infoTrack.value = null
    }

    fun openAddToPlaylist(track: Track) {
        _trackMenu.value = null
        _addToPlaylistTrack.value = track
    }

    fun closeAddToPlaylist() {
        _addToPlaylistTrack.value = null
    }

    // ---------------------------------------------------------------------
    // Listas
    // ---------------------------------------------------------------------

    fun addToPlaylist(playlist: Playlist, track: Track) {
        val added = library.addToPlaylist(playlist.id, track.id)
        toast(if (added) "Añadida a «${playlist.name}»" else "Ya estaba en «${playlist.name}»")
    }

    fun removeFromPlaylist(playlistId: String, track: Track) {
        library.removeFromPlaylist(playlistId, track.id)
        toast("Quitada de la lista")
    }

    fun requestCreatePlaylist(addTrackId: String? = null) {
        _playlistDialog.value = PlaylistDialogState(PlaylistDialogMode.CREATE, addTrackId = addTrackId)
    }

    fun requestRenamePlaylist(playlist: Playlist) {
        _playlistDialog.value = PlaylistDialogState(PlaylistDialogMode.RENAME, playlist = playlist)
    }

    fun dismissPlaylistDialog() {
        _playlistDialog.value = null
    }

    fun confirmPlaylistDialog(name: String) {
        val dialog = _playlistDialog.value ?: return
        val clean = name.trim()
        if (clean.isEmpty()) {
            toast("Escribe un nombre para la lista")
            return
        }
        when (dialog.mode) {
            PlaylistDialogMode.CREATE -> {
                val created = library.createPlaylist(clean)
                if (created == null) {
                    toast("No se pudo crear la lista")
                    return
                }
                val addTrackId = dialog.addTrackId
                if (addTrackId != null) {
                    library.addToPlaylist(created.id, addTrackId)
                    toast("Añadida a «${created.name}»")
                } else {
                    toast("Lista «${created.name}» creada")
                    push(Screen.PlaylistDetail(created.id))
                }
            }
            PlaylistDialogMode.RENAME -> {
                val playlist = dialog.playlist ?: return
                if (library.renamePlaylist(playlist.id, clean)) toast("Lista renombrada")
            }
        }
        _playlistDialog.value = null
    }

    fun deletePlaylist(playlist: Playlist) {
        val current = _navStack.value.lastOrNull()
        if (current is Screen.PlaylistDetail && current.id == playlist.id) pop()
        library.deletePlaylist(playlist.id)
        toast("Lista «${playlist.name}» eliminada")
    }

    // ---------------------------------------------------------------------
    // Listas inteligentes, mezclas y colas guardadas
    // ---------------------------------------------------------------------

    fun requestCreateSmartPlaylist() {
        push(Screen.SmartPlaylistEditor(null))
    }

    fun requestEditSmartPlaylist(smart: SmartPlaylist) {
        push(Screen.SmartPlaylistEditor(smart.id))
    }

    fun saveSmartPlaylist(
        smartId: String?,
        name: String,
        matchAll: Boolean,
        rules: List<SmartRule>,
        limit: Int,
    ) {
        val clean = name.trim()
        if (clean.isEmpty()) {
            toast("Escribe un nombre para la lista inteligente")
            return
        }
        if (rules.isEmpty()) {
            toast("Añade al menos una regla")
            return
        }
        if (smartId == null) {
            val created = library.createSmartPlaylist(clean, matchAll, rules, limit) ?: return
            _navStack.update { stack ->
                if (stack.lastOrNull() is Screen.SmartPlaylistEditor) stack.dropLast(1) + Screen.SmartDetail(created.id)
                else stack + Screen.SmartDetail(created.id)
            }
            toast("Lista inteligente «${created.name}» creada")
        } else {
            val existing = library.state.value.smartPlaylists.firstOrNull { it.id == smartId } ?: return
            val updated = existing.copy(name = clean, matchAll = matchAll, rules = rules, limit = limit.coerceAtLeast(0))
            if (library.updateSmartPlaylist(updated)) {
                toast("Lista inteligente actualizada")
                pop()
            }
        }
    }

    fun deleteSmartPlaylist(smart: SmartPlaylist) {
        removeScreens { it is Screen.SmartDetail && it.id == smart.id || it is Screen.SmartPlaylistEditor && it.smartId == smart.id }
        library.deleteSmartPlaylist(smart.id)
        toast("Lista «${smart.name}» eliminada")
    }

    fun openMix(mixId: String) {
        push(Screen.MixDetail(mixId))
    }

    fun saveCurrentQueue(name: String): Boolean {
        val state = playback.state.value
        val queue = playback.queue()
        if (queue.isEmpty()) {
            toast("La cola está vacía")
            return false
        }
        val saved = library.saveQueue(
            name = name,
            trackIds = queue.map { it.mediaId },
            index = state.queueIndex,
            positionMs = state.positionMs,
            shuffle = state.shuffle,
            repeatMode = state.repeatMode,
        )
        if (saved == null) {
            toast("No se pudo guardar la cola")
            return false
        }
        toast("Cola guardada como «${saved.name}»")
        return true
    }

    fun loadSavedQueue(saved: SavedQueue) {
        val tracks = library.tracksByIds(saved.trackIds)
        if (tracks.isEmpty()) {
            toast("Las pistas de esta cola ya no están en tu biblioteca")
            return
        }
        playback.loadQueue(
            tracks = tracks,
            index = saved.index,
            positionMs = saved.positionMs,
            shuffle = saved.shuffle,
            repeatMode = saved.repeatMode,
        )
        if (_navStack.value.lastOrNull() != Screen.NowPlaying) push(Screen.NowPlaying)
        toast("Cola «${saved.name}» cargada")
    }

    fun deleteSavedQueue(saved: SavedQueue) {
        library.deleteSavedQueue(saved.id)
        toast("Cola «${saved.name}» eliminada")
    }

    // ---------------------------------------------------------------------
    // Importar y exportar M3U
    // ---------------------------------------------------------------------

    fun importM3u(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("No se pudo abrir el archivo")
                    val baseDir = runCatching { File(uri.path ?: "").parent }.getOrNull()
                    val entries = M3u.parse(text, baseDir)
                    val matched = M3u.matchTracks(entries, library.tracksSnapshot())
                    // El id de documento SAF suele ser opaco (por ejemplo «msf:68»); el nombre
                    // visible se consulta al proveedor y solo se cae al último segmento si falla.
                    val rawName = runCatching {
                        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        }
                    }.getOrNull()
                        ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':').orEmpty()
                    val name = rawName.substringBeforeLast('.').trim().ifEmpty { "Lista importada" }.take(60)
                    Triple(name, matched, entries.size)
                }
            }
            result.onSuccess { (name, tracks, parsed) ->
                if (tracks.isEmpty()) {
                    toast("La lista tiene $parsed rutas y ninguna coincide con tu biblioteca")
                    return@onSuccess
                }
                val playlist = library.importPlaylist(name, tracks.map { it.id })
                if (playlist == null) {
                    toast("No se pudo crear la lista")
                } else {
                    toast("Importadas ${tracks.size} pistas en «${playlist.name}»")
                    push(Screen.PlaylistDetail(playlist.id))
                }
            }.onFailure { error ->
                toast("No se pudo leer la lista M3U: ${error.message ?: "archivo no válido"}")
            }
        }
    }

    fun exportM3u(uri: Uri, tracks: List<Track>, baseDir: String?) {
        if (tracks.isEmpty()) {
            toast("No hay pistas que exportar")
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = M3u.build(tracks, baseDir)
                    val stream = app.contentResolver.openOutputStream(uri, "wt") ?: error("No se pudo abrir el destino")
                    stream.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
                }.isSuccess
            }
            toast(if (ok) "Lista M3U exportada (${tracks.size} pistas)" else "No se pudo exportar la lista M3U")
        }
    }

    // ---------------------------------------------------------------------
    // Letras LRC
    // ---------------------------------------------------------------------

    fun saveLyrics(track: Track, text: String) {
        if (track.isCueTrack) {
            // Todas las pistas de una hoja CUE comparten el .lrc de la imagen; guardar desde una
            // de ellas sobrescribiría la letra de las demás.
            toast("Las pistas de una hoja CUE comparten el .lrc de la imagen y no se editan desde aquí")
            return
        }
        viewModelScope.launch {
            val clean = text.trim()
            val ok = withContext(Dispatchers.IO) {
                if (clean.isEmpty()) {
                    runCatching { LyricsLoader.sidecarFile(track)?.delete() ?: true }.getOrDefault(false)
                } else {
                    LyricsLoader.saveSidecar(track, clean)
                }
            }
            if (ok) {
                toast(if (clean.isEmpty()) "Letra eliminada" else "Letra guardada en ${File(track.path).nameWithoutExtension}.lrc")
                rescan(silent = true, forcePaths = setOf(track.path))
            } else {
                toast("No se pudo guardar la letra junto al archivo de audio")
            }
        }
    }

    // ---------------------------------------------------------------------
    // Copia de seguridad
    // ---------------------------------------------------------------------

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val payload = BackupManager.buildPayload(
                        appVersion = BuildConfig.VERSION_NAME,
                        tracks = library.tracksSnapshot(),
                        collectionsJson = library.exportCollectionsJson(),
                        equalizerJson = app.equalizerController.exportState(),
                        audioFxJson = app.audioFxController.exportState(),
                        settingsJson = app.settingsStore.exportState(),
                        scrobbleJson = app.scrobbleRepository.exportState(),
                        playbackQueue = app.playbackPrefs.load().takeIf { it.queueIds.isNotEmpty() },
                    )
                    val stream = app.contentResolver.openOutputStream(uri) ?: error("No se pudo abrir el archivo de destino")
                    stream.use { BackupManager.writeZip(payload, it) }
                }
            }
            outcome.onSuccess { toast("Copia de seguridad exportada sin credenciales de scrobbling") }
                .onFailure { toast("No se pudo exportar la copia: ${it.message ?: "error de escritura"}") }
        }
    }

    fun importBackup(uri: Uri, includeScrobbleCredentials: Boolean = false) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val payload = app.contentResolver.openInputStream(uri)?.use { BackupManager.readZip(it) }
                        ?: error("El archivo no es una copia de seguridad de Surco")
                    if (payload.version < 1) error("La copia no tiene un formato reconocido")
                    if (payload.version > BACKUP_VERSION) error("La copia es de una versión más reciente de Surco")
                    val maybeTracks: List<BackupTrackRef>? = payload.tracks
                    val refs = maybeTracks.orEmpty()
                    val collectionsJson: String? = payload.collectionsJson
                    if (collectionsJson.isNullOrBlank()) error("La copia no contiene colecciones")
                    val currentTracks = library.tracksSnapshot()
                    val remap = if (refs.isNotEmpty()) {
                        BackupManager.buildIdRemap(refs, currentTracks)
                    } else null
                    val matched = if (remap != null) BackupManager.countMatched(refs, remap) else 0
                    // Fase 1: validar todas las secciones antes de tocar nada. Una copia con
                    // cualquier bloque presente pero ilegible no se aplica a medias.
                    if (!library.canRestoreCollectionsJson(collectionsJson, remap)) {
                        error("No se pudieron leer las colecciones")
                    }
                    payload.equalizerJson?.takeIf { it.isNotBlank() }?.let {
                        if (!app.equalizerController.canImportState(it)) error("No se pudo leer el ecualizador de la copia")
                    }
                    payload.audioFxJson?.takeIf { it.isNotBlank() }?.let {
                        if (!app.audioFxController.canImportState(it)) error("No se pudieron leer los efectos de la copia")
                    }
                    payload.settingsJson?.takeIf { it.isNotBlank() }?.let {
                        if (!app.settingsStore.canImportState(it)) error("No se pudieron leer los ajustes de la copia")
                    }
                    payload.scrobbleJson?.takeIf { it.isNotBlank() }?.let {
                        if (!app.scrobbleRepository.canImportState(it, includeScrobbleCredentials)) {
                            error("No se pudieron leer los datos de scrobbling de la copia")
                        }
                    }
                    val restoredQueue = payload.playbackQueue?.let { BackupManager.remapSavedPlayback(it, remap) }
                    // Fase 2: aplicar. Todo lo de la fase 1 ya parseó, así que esto no debería fallar.
                    if (!library.restoreCollectionsJson(collectionsJson, remap)) error("No se pudieron leer las colecciones")
                    payload.equalizerJson?.takeIf { it.isNotBlank() }?.let { app.equalizerController.importState(it) }
                    payload.audioFxJson?.takeIf { it.isNotBlank() }?.let { app.audioFxController.importState(it) }
                    payload.settingsJson?.takeIf { it.isNotBlank() }?.let { app.settingsStore.importState(it) }
                    payload.scrobbleJson?.takeIf { it.isNotBlank() }?.let {
                        app.scrobbleRepository.importState(it, includeCredentials = includeScrobbleCredentials)
                    }
                    if (restoredQueue != null) {
                        if (restoredQueue.queueIds.isEmpty()) app.playbackPrefs.clear()
                        else app.playbackPrefs.saveQueue(restoredQueue)
                    }
                    library.flushPersistence()
                    "Copia restaurada · $matched de ${refs.size} pistas enlazadas"
                }
            }
            outcome.onSuccess { message ->
                toast(message)
                rescan(silent = true)
            }.onFailure { error ->
                toast("No se pudo importar la copia: ${error.message ?: "archivo no válido"}")
            }
        }
    }

    // ---------------------------------------------------------------------
    // Carátula personalizada de álbum (decodifica y escribe en IO, nunca en el hilo de UI)
    // ---------------------------------------------------------------------

    fun setCustomCover(albumKey: String, bytes: ByteArray) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { library.setCustomCover(albumKey, bytes) }
            toast(if (ok) "Carátula del álbum actualizada" else "No se pudo guardar la carátula")
        }
    }

    fun clearCustomCover(albumKey: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { library.clearCustomCover(albumKey) }
            toast("Carátula personalizada quitada")
        }
    }

    // ---------------------------------------------------------------------
    // Edición de etiquetas FLAC
    // ---------------------------------------------------------------------

    fun saveTags(
        track: Track,
        edit: TagEdit,
        newCoverJpeg: ByteArray?,
        removeCover: Boolean,
        onResult: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { FlacTagEditor.save(File(track.path), edit, newCoverJpeg, removeCover) }
            }
            if (result.isSuccess) {
                toast("Etiquetas guardadas")
                rescan(silent = true, forcePaths = setOf(track.path))
                onResult(true, null)
            } else {
                val message = result.exceptionOrNull()?.message ?: "No se pudieron guardar las etiquetas"
                toast(message)
                onResult(false, message)
            }
        }
    }

    /** Aplica los mismos metadatos a todos los FLAC editables de una carpeta. */
    fun applyBatchTags(
        folderPath: String,
        genre: String?,
        albumArtist: String?,
        year: Int?,
        comment: String?,
        onResult: (Int, Int) -> Unit,
    ) {
        val targets = library.state.value.tracks.filter { it.folderPath == folderPath && it.canEditTags }
        if (targets.isEmpty()) {
            toast("No hay archivos FLAC editables en esa carpeta")
            onResult(0, 0)
            return
        }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                var ok = 0
                var failed = 0
                for (track in targets) {
                    val edit = TagEdit(
                        title = track.title,
                        artist = track.artist.takeUnless { it == "Artista desconocido" }.orEmpty(),
                        album = track.album.takeUnless { it == "Sin álbum" }.orEmpty(),
                        albumArtist = albumArtist ?: track.albumArtist,
                        trackNumber = track.trackNumber,
                        discNumber = track.discNumber,
                        year = year ?: track.year,
                        genre = genre ?: track.genre.orEmpty(),
                        composer = track.composer.orEmpty(),
                        comment = comment ?: track.comment.orEmpty(),
                        lyrics = track.embeddedLyrics.orEmpty(),
                    )
                    val done = runCatching { FlacTagEditor.save(File(track.path), edit) }.isSuccess
                    if (done) ok++ else failed++
                }
                ok to failed
            }
            val (ok, failed) = outcome
            if (ok > 0) rescan(silent = true, forcePaths = targets.map { it.path }.toSet())
            val suffix = if (failed > 0) " · $failed con error" else ""
            toast("Etiquetas aplicadas a $ok ${if (ok == 1) "pista" else "pistas"}$suffix")
            onResult(ok, failed)
        }
    }

    // ---------------------------------------------------------------------
    // Mensajes
    // ---------------------------------------------------------------------

    fun toast(message: String) {
        _messages.trySend(message)
    }

    companion object {
        private const val KEY_ONBOARDING_DONE = "done"
        private const val BACKUP_VERSION = 1
    }
}

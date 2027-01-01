package com.pedro.surco.data

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class LibraryRepository(context: Context) {

    private data class CollectionsData(
        val playlists: List<Playlist> = emptyList(),
        val favorites: List<String> = emptyList(),
        val recentIds: List<String> = emptyList(),
        val lastScanMs: Long = 0L,
        val ratings: Map<String, Int> = emptyMap(),
        val playCounts: Map<String, Int> = emptyMap(),
        val lastPlayedMs: Map<String, Long> = emptyMap(),
        val dateAddedMs: Map<String, Long> = emptyMap(),
        val history: List<PlayHistoryEntry> = emptyList(),
        val smartPlaylists: List<SmartPlaylist> = emptyList(),
        val savedQueues: List<SavedQueue> = emptyList(),
        val customCovers: Map<String, String> = emptyMap(),
    )

    private val appContext = context.applicationContext
    private val gson = Gson()
    private val tracksFile = File(appContext.filesDir, "library_tracks_v1.json")
    private val collectionsFile = File(appContext.filesDir, "library_collections_v1.json")

    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    @Volatile
    private var tracks: List<Track> = emptyList()
    @Volatile
    private var tracksById: Map<String, Track> = emptyMap()
    private val playlists = mutableListOf<Playlist>()
    private val favorites = mutableListOf<String>()
    private val recentIds = mutableListOf<String>()
    private val ratings = mutableMapOf<String, Int>()
    private val playCounts = mutableMapOf<String, Int>()
    private val lastPlayedMs = mutableMapOf<String, Long>()
    private val dateAddedMs = mutableMapOf<String, Long>()
    private val history = mutableListOf<PlayHistoryEntry>()
    private val smartPlaylists = mutableListOf<SmartPlaylist>()
    private val savedQueues = mutableListOf<SavedQueue>()
    private val customCovers = mutableMapOf<String, String>()

    @Volatile
    private var customCoversView: Map<String, String> = emptyMap()
    private var lastScanMs: Long = 0L
    private var loaded = false

    // Un solo hilo para todos los JSON: las escrituras quedan ordenadas y fuera del hilo
    // llamante (que suele ser el principal al tocar favoritos, listas o calificaciones).
    private val persistExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "surco-library-persist").apply { isDaemon = true }
    }

    @Synchronized
    fun loadIfNeeded() {
        if (loaded) return
        runCatching {
            if (tracksFile.isFile) {
                val array = gson.fromJson(tracksFile.readText(Charsets.UTF_8), Array<Track>::class.java)
                tracks = array?.filterNotNull().orEmpty()
            }
        }.onFailure { Log.w(TAG, "No se pudo cargar la biblioteca: ${it.message}") }

        runCatching {
            if (collectionsFile.isFile) {
                val data = gson.fromJson(collectionsFile.readText(Charsets.UTF_8), CollectionsData::class.java)
                if (data != null) readCollectionsLocked(data)
            }
        }.onFailure { Log.w(TAG, "No se pudieron cargar las listas: ${it.message}") }

        tracksById = tracks.associateBy { it.id }
        loaded = true
        rebuildStateLocked()
    }

    private fun readCollectionsLocked(data: CollectionsData) {
        playlists.clear()
        playlists.addAll(data.playlists.orEmpty().filter { it.id.isNotBlank() })
        favorites.clear()
        favorites.addAll(data.favorites.orEmpty())
        recentIds.clear()
        recentIds.addAll(data.recentIds.orEmpty())
        lastScanMs = data.lastScanMs
        ratings.clear()
        ratings.putAll(data.ratings.orEmpty())
        playCounts.clear()
        playCounts.putAll(data.playCounts.orEmpty())
        lastPlayedMs.clear()
        lastPlayedMs.putAll(data.lastPlayedMs.orEmpty())
        dateAddedMs.clear()
        dateAddedMs.putAll(data.dateAddedMs.orEmpty())
        history.clear()
        history.addAll(data.history.orEmpty().filter { it.trackId.isNotBlank() })
        smartPlaylists.clear()
        smartPlaylists.addAll(data.smartPlaylists.orEmpty().filter { it.id.isNotBlank() })
        savedQueues.clear()
        savedQueues.addAll(data.savedQueues.orEmpty().filter { it.id.isNotBlank() })
        customCovers.clear()
        customCovers.putAll(data.customCovers.orEmpty().filter { File(it.value).isFile })
        syncCoversView()
    }

    @Synchronized
    fun applyScan(result: ScanResult) {
        tracks = result.tracks
        tracksById = tracks.associateBy { it.id }
        lastScanMs = System.currentTimeMillis()
        ensureDateAddedLocked()
        // Las listas, favoritos y recientes conservan sus IDs aunque una pista quede fuera del
        // análisis actual (por ejemplo, al limitar la biblioteca a una carpeta). Las pantallas
        // solo muestran los IDs que existen en la biblioteca, así que al volver a ampliar la
        // carpeta las colecciones recuperan sus pistas.
        persistTracksLocked()
        persistCollectionsLocked()
        rebuildStateLocked()
    }

    private fun ensureDateAddedLocked() {
        val now = System.currentTimeMillis()
        var missing = 0
        tracks.forEachIndexed { index, track ->
            if (track.id !in dateAddedMs) {
                dateAddedMs[track.id] = now - missing * 1000L - index
                missing++
            }
        }
    }

    fun setScanning(scanning: Boolean, done: Int = 0, total: Int = 0) {
        _state.update { it.copy(scanning = scanning, scanDone = done, scanTotal = total) }
    }

    fun setScanProgress(done: Int, total: Int) {
        _state.update { it.copy(scanning = true, scanDone = done, scanTotal = total) }
    }

    // ---------------------------------------------------------------------
    // Consultas
    // ---------------------------------------------------------------------

    fun tracksSnapshot(): List<Track> = tracks

    fun findTrack(id: String): Track? = tracksById[id]

    fun tracksByIds(ids: List<String>): List<Track> = ids.mapNotNull { tracksById[it] }

    fun artForTrack(track: Track?): String? {
        if (track == null) return null
        return customCoversView[albumKeyOf(track)] ?: track.artPath
    }

    // ---------------------------------------------------------------------
    // Favoritos, recientes, calificaciones e historial
    // ---------------------------------------------------------------------

    @Synchronized
    fun isFavorite(trackId: String): Boolean = trackId in favorites

    @Synchronized
    fun toggleFavorite(trackId: String): Boolean {
        if (trackId !in tracksById) return false
        val nowFavorite: Boolean
        if (favorites.remove(trackId)) {
            nowFavorite = false
        } else {
            favorites.add(0, trackId)
            nowFavorite = true
        }
        persistCollectionsLocked()
        publishCollectionsLocked()
        return nowFavorite
    }

    @Synchronized
    fun markRecent(trackId: String) {
        if (trackId !in tracksById) return
        recentIds.remove(trackId)
        recentIds.add(0, trackId)
        while (recentIds.size > MAX_RECENT) recentIds.removeAt(recentIds.lastIndex)
        persistCollectionsLocked()
        publishCollectionsLocked()
    }

    /** Suma una reproducción, actualiza la última escucha y anota la entrada en el historial. */
    @Synchronized
    fun recordPlay(trackId: String) {
        if (trackId !in tracksById) return
        val now = System.currentTimeMillis()
        playCounts[trackId] = (playCounts[trackId] ?: 0) + 1
        lastPlayedMs[trackId] = now
        history.add(0, PlayHistoryEntry(trackId, now))
        while (history.size > MAX_HISTORY) history.removeAt(history.lastIndex)
        persistCollectionsLocked()
        publishCollectionsLocked()
    }

    /** Calificación de 0 a 5 estrellas; 0 borra la calificación. */
    @Synchronized
    fun setRating(trackId: String, rating: Int): Boolean {
        if (trackId !in tracksById) return false
        val clean = rating.coerceIn(0, 5)
        if (clean == 0) ratings.remove(trackId) else ratings[trackId] = clean
        persistCollectionsLocked()
        publishCollectionsLocked()
        return true
    }

    // ---------------------------------------------------------------------
    // Listas de reproducción
    // ---------------------------------------------------------------------

    @Synchronized
    fun createPlaylist(name: String): Playlist? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = clean,
            trackIds = emptyList(),
            createdAt = System.currentTimeMillis(),
        )
        playlists.add(playlist)
        persistCollectionsLocked()
        publishCollectionsLocked()
        return playlist
    }

    @Synchronized
    fun importPlaylist(name: String, trackIds: List<String>): Playlist? {
        val clean = name.trim().ifEmpty { "Lista importada" }
        val valid = trackIds.filter { it in tracksById }.distinct()
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = clean,
            trackIds = valid,
            createdAt = System.currentTimeMillis(),
        )
        playlists.add(playlist)
        persistCollectionsLocked()
        publishCollectionsLocked()
        return playlist
    }

    @Synchronized
    fun renamePlaylist(id: String, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty()) return false
        val index = playlists.indexOfFirst { it.id == id }
        if (index < 0) return false
        playlists[index] = playlists[index].copy(name = clean)
        persistCollectionsLocked()
        publishCollectionsLocked()
        return true
    }

    @Synchronized
    fun deletePlaylist(id: String) {
        if (playlists.removeAll { it.id == id }) {
            persistCollectionsLocked()
            publishCollectionsLocked()
        }
    }

    /** Devuelve true si se añadió; false si ya estaba o la lista no existe. */
    @Synchronized
    fun addToPlaylist(playlistId: String, trackId: String): Boolean {
        if (trackId !in tracksById) return false
        val index = playlists.indexOfFirst { it.id == playlistId }
        if (index < 0) return false
        val playlist = playlists[index]
        if (trackId in playlist.trackIds) return false
        playlists[index] = playlist.copy(trackIds = playlist.trackIds + trackId)
        persistCollectionsLocked()
        publishCollectionsLocked()
        return true
    }

    @Synchronized
    fun addAllToPlaylist(playlistId: String, trackIds: List<String>): Int {
        val index = playlists.indexOfFirst { it.id == playlistId }
        if (index < 0) return 0
        val playlist = playlists[index]
        val newIds = trackIds.filter { it in tracksById && it !in playlist.trackIds }.distinct()
        if (newIds.isEmpty()) return 0
        playlists[index] = playlist.copy(trackIds = playlist.trackIds + newIds)
        persistCollectionsLocked()
        publishCollectionsLocked()
        return newIds.size
    }

    @Synchronized
    fun removeFromPlaylist(playlistId: String, trackId: String) {
        val index = playlists.indexOfFirst { it.id == playlistId }
        if (index < 0) return
        val playlist = playlists[index]
        if (trackId !in playlist.trackIds) return
        playlists[index] = playlist.copy(trackIds = playlist.trackIds - trackId)
        persistCollectionsLocked()
        publishCollectionsLocked()
    }

    // ---------------------------------------------------------------------
    // Listas inteligentes
    // ---------------------------------------------------------------------

    @Synchronized
    fun createSmartPlaylist(name: String, matchAll: Boolean, rules: List<SmartRule>, limit: Int): SmartPlaylist? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val smart = SmartPlaylist(
            id = "smart_" + UUID.randomUUID().toString(),
            name = clean,
            matchAll = matchAll,
            rules = rules,
            limit = limit.coerceAtLeast(0),
            createdAt = System.currentTimeMillis(),
        )
        smartPlaylists.add(smart)
        persistCollectionsLocked()
        publishCollectionsLocked()
        return smart
    }

    @Synchronized
    fun updateSmartPlaylist(smart: SmartPlaylist): Boolean {
        val index = smartPlaylists.indexOfFirst { it.id == smart.id }
        if (index < 0) return false
        val clean = smart.name.trim()
        if (clean.isEmpty()) return false
        smartPlaylists[index] = smart.copy(name = clean, limit = smart.limit.coerceAtLeast(0))
        persistCollectionsLocked()
        publishCollectionsLocked()
        return true
    }

    @Synchronized
    fun deleteSmartPlaylist(id: String) {
        if (smartPlaylists.removeAll { it.id == id }) {
            persistCollectionsLocked()
            publishCollectionsLocked()
        }
    }

    @Synchronized
    fun smartTracks(smart: SmartPlaylist): List<Track> = SmartPlaylists.evaluate(
        tracks,
        smart,
        SmartContext(favorites.toSet(), HashMap(ratings), HashMap(playCounts), HashMap(lastPlayedMs)),
    )

    // ---------------------------------------------------------------------
    // Colas guardadas
    // ---------------------------------------------------------------------

    @Synchronized
    fun saveQueue(
        name: String,
        trackIds: List<String>,
        index: Int,
        positionMs: Long,
        shuffle: Boolean,
        repeatMode: Int,
    ): SavedQueue? {
        val clean = name.trim().ifEmpty { "Cola sin nombre" }
        val valid = trackIds.filter { it in tracksById }
        if (valid.isEmpty()) return null
        val removedBefore = trackIds.take(index.coerceIn(0, trackIds.size)).count { it !in valid }
        val queue = SavedQueue(
            id = UUID.randomUUID().toString(),
            name = clean,
            trackIds = valid,
            index = (index - removedBefore).coerceIn(0, (valid.size - 1).coerceAtLeast(0)),
            positionMs = positionMs.coerceAtLeast(0L),
            shuffle = shuffle,
            repeatMode = repeatMode,
            savedAt = System.currentTimeMillis(),
        )
        savedQueues.add(0, queue)
        while (savedQueues.size > MAX_SAVED_QUEUES) savedQueues.removeAt(savedQueues.lastIndex)
        persistCollectionsLocked()
        publishCollectionsLocked()
        return queue
    }

    @Synchronized
    fun renameSavedQueue(id: String, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty()) return false
        val index = savedQueues.indexOfFirst { it.id == id }
        if (index < 0) return false
        savedQueues[index] = savedQueues[index].copy(name = clean)
        persistCollectionsLocked()
        publishCollectionsLocked()
        return true
    }

    @Synchronized
    fun deleteSavedQueue(id: String) {
        if (savedQueues.removeAll { it.id == id }) {
            persistCollectionsLocked()
            publishCollectionsLocked()
        }
    }

    // ---------------------------------------------------------------------
    // Carátulas personalizadas
    // ---------------------------------------------------------------------

    /**
     * Guarda la carátula personalizada. Decodifica y escribe el JPEG, así que debe llamarse
     * fuera del hilo principal; la persistencia del mapa ya se difiere al ejecutor propio.
     */
    @Synchronized
    fun setCustomCover(albumKey: String, bytes: ByteArray): Boolean {
        if (albumKey.isBlank() || bytes.isEmpty()) return false
        val saved = ArtStore.saveArtwork(appContext, "custom_" + ArtStore.md5Hex(albumKey).take(16), bytes, 960) ?: return false
        customCovers[albumKey] = saved
        syncCoversView()
        persistCollectionsLocked()
        rebuildStateLocked()
        return true
    }

    @Synchronized
    fun clearCustomCover(albumKey: String) {
        val removed = customCovers.remove(albumKey) ?: return
        syncCoversView()
        persistCollectionsLocked()
        rebuildStateLocked()
        // El archivo ya no se referencia: se borra fuera del hilo llamante.
        persistExecutor.execute { runCatching { File(removed).delete() } }
    }

    @Synchronized
    fun hasCustomCover(albumKey: String): Boolean = albumKey in customCovers

    private fun syncCoversView() {
        customCoversView = HashMap(customCovers)
    }

    // ---------------------------------------------------------------------
    // Exportar y restaurar colecciones (lo usa BackupManager)
    // ---------------------------------------------------------------------

    @Synchronized
    fun exportCollectionsJson(): String = gson.toJson(snapshotCollectionsLocked())

    /**
     * Sustituye las colecciones por las de [json]. Si [remap] no es null, los IDs de pista se
     * traducen con ese mapa y se descartan los que no tengan equivalente en la biblioteca actual.
     */
    /**
     * Primera fase de la restauración: parsea y prepara el candidato completo sin tocar el
     * estado actual. Si algo falla aquí, la copia no se aplica en absoluto.
     */
    @Synchronized
    fun canRestoreCollectionsJson(json: String, remap: Map<String, String>?): Boolean =
        runCatching { buildRestoredCollectionsLocked(json, remap) != null }.getOrDefault(false)

    @Synchronized
    fun restoreCollectionsJson(json: String, remap: Map<String, String>?): Boolean = runCatching {
        val restored = buildRestoredCollectionsLocked(json, remap) ?: return false
        val droppedCovers = customCovers.values.toList()
        readCollectionsLocked(restored)
        persistCollectionsLocked()
        rebuildStateLocked()
        // Las carátulas personalizadas apuntan a archivos locales que no viajan en la copia.
        if (droppedCovers.isNotEmpty()) {
            persistExecutor.execute { droppedCovers.forEach { runCatching { File(it).delete() } } }
        }
        true
    }.getOrDefault(false)

    /**
     * Construye las colecciones que deja la copia, ya remapeadas y acotadas, sin mutar nada.
     * Los topes son generosos: solo frenan copias malformadas que el límite de 8 MB del ZIP
     * dejaría pasar con listas absurdas.
     */
    private fun buildRestoredCollectionsLocked(json: String, remap: Map<String, String>?): CollectionsData? {
        val data = gson.fromJson(json, CollectionsData::class.java) ?: return null
        fun mapId(id: String): String? = if (remap == null) id else remap[id]
        fun mapList(ids: List<String>?): List<String> = ids.orEmpty().mapNotNull { mapId(it) }

        val restoredPlaylists = data.playlists.orEmpty().take(MAX_RESTORED_PLAYLISTS)
            .filter { it.id.isNotBlank() }
            .map { it.copy(trackIds = mapList(it.trackIds).distinct().take(MAX_RESTORED_TRACKS_PER_LIST)) }
        val restoredFavorites = mapList(data.favorites).distinct().take(MAX_RESTORED_TRACKS_PER_LIST)
        val restoredRecent = mapList(data.recentIds).distinct().take(MAX_RECENT)
        val restoredRatings = LinkedHashMap<String, Int>()
        data.ratings.orEmpty().forEach { (key, value) ->
            mapId(key)?.let { restoredRatings[it] = value.coerceIn(1, 5) }
        }
        val restoredCounts = LinkedHashMap<String, Int>()
        data.playCounts.orEmpty().forEach { (key, value) ->
            mapId(key)?.let { restoredCounts[it] = value.coerceAtLeast(0) }
        }
        val restoredPlayed = LinkedHashMap<String, Long>()
        data.lastPlayedMs.orEmpty().forEach { (key, value) ->
            mapId(key)?.let { restoredPlayed[it] = value }
        }
        // La fecha de alta solo se conserva para pistas que ya existían en este dispositivo.
        val restoredAdded = LinkedHashMap<String, Long>()
        data.dateAddedMs.orEmpty().forEach { (key, value) -> mapId(key)?.let { restoredAdded[it] = value } }
        dateAddedMs.forEach { (key, value) -> if (key !in restoredAdded) restoredAdded[key] = value }
        val restoredHistory = data.history.orEmpty()
            .mapNotNull { entry -> mapId(entry.trackId)?.let { PlayHistoryEntry(it, entry.playedAtMs) } }
            .take(MAX_HISTORY)
        val restoredSmart = data.smartPlaylists.orEmpty().take(MAX_RESTORED_SMART)
            .filter { it.id.isNotBlank() }
        val restoredQueues = data.savedQueues.orEmpty().take(MAX_SAVED_QUEUES)
            .filter { it.id.isNotBlank() }
            .map { BackupManager.remapSavedQueue(it, remap) }
        return CollectionsData(
            playlists = restoredPlaylists,
            favorites = restoredFavorites,
            recentIds = restoredRecent,
            lastScanMs = data.lastScanMs,
            ratings = restoredRatings,
            playCounts = restoredCounts,
            lastPlayedMs = restoredPlayed,
            dateAddedMs = restoredAdded,
            history = restoredHistory,
            smartPlaylists = restoredSmart,
            savedQueues = restoredQueues,
            customCovers = emptyMap(),
        )
    }

    private fun trimHistoryLocked() {
        while (history.size > MAX_HISTORY) history.removeAt(history.lastIndex)
    }

    private fun snapshotCollectionsLocked(): CollectionsData = CollectionsData(
        playlists = playlists.toList(),
        favorites = favorites.toList(),
        recentIds = recentIds.toList(),
        lastScanMs = lastScanMs,
        ratings = HashMap(ratings),
        playCounts = HashMap(playCounts),
        lastPlayedMs = HashMap(lastPlayedMs),
        dateAddedMs = HashMap(dateAddedMs),
        history = history.toList(),
        smartPlaylists = smartPlaylists.toList(),
        savedQueues = savedQueues.toList(),
        customCovers = HashMap(customCovers),
    )

    // ---------------------------------------------------------------------
    // Internos
    // ---------------------------------------------------------------------

    private fun persistTracksLocked() {
        val json = gson.toJson(tracks)
        persistExecutor.execute {
            runCatching { writeAtomic(tracksFile, json) }
                .onFailure { Log.w(TAG, "No se pudo guardar la biblioteca: ${it.message}") }
        }
    }

    private fun persistCollectionsLocked() {
        val json = gson.toJson(snapshotCollectionsLocked())
        persistExecutor.execute {
            runCatching { writeAtomic(collectionsFile, json) }
                .onFailure { Log.w(TAG, "No se pudieron guardar las listas: ${it.message}") }
        }
    }

    /** Espera a que el ejecutor de persistencia vacíe lo ya encolado. Para restauraciones y pruebas. */
    fun flushPersistence() {
        runCatching { persistExecutor.submit { }.get(10, TimeUnit.SECONDS) }
    }

    private fun writeAtomic(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        try {
            tmp.writeText(text, Charsets.UTF_8)
            // Renombrar encima del destino sin borrarlo antes: si el proceso muere a mitad,
            // el archivo anterior sigue intacto en vez de perder la biblioteca entera.
            try {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            tmp.delete()
        }
    }

    private fun collectionsCopy(source: LibraryUiState): LibraryUiState = source.copy(
        playlists = playlists.toList(),
        favorites = favorites.toList(),
        recentIds = recentIds.toList(),
        ratings = HashMap(ratings),
        playCounts = HashMap(playCounts),
        lastPlayedMs = HashMap(lastPlayedMs),
        dateAddedMs = HashMap(dateAddedMs),
        smartPlaylists = smartPlaylists.toList(),
        savedQueues = savedQueues.toList(),
        history = history.toList(),
        mixes = MixBuilder.build(tracks, favorites.toList(), HashMap(playCounts), HashMap(lastPlayedMs), HashMap(dateAddedMs), System.currentTimeMillis()),
        loaded = true,
    )

    private fun publishCollectionsLocked() {
        _state.update { collectionsCopy(it) }
    }

    private fun rebuildStateLocked() {
        val previous = _state.value
        val sortedTracks = tracks.sortedWith(
            compareBy<Track>({ it.title.lowercase(Locale.ROOT) }, { it.artist.lowercase(Locale.ROOT) })
        )
        val albums = buildAlbums(tracks)
        val artists = buildArtists(tracks, albums)
        val folders = buildFolders(tracks)
        val base = LibraryUiState(
            tracks = sortedTracks,
            albums = albums,
            artists = artists,
            folders = folders,
            scanning = previous.scanning,
            scanDone = previous.scanDone,
            scanTotal = previous.scanTotal,
            lastScanMs = lastScanMs,
            loaded = true,
        )
        _state.value = collectionsCopy(base)
    }

    fun albumKeyOf(track: Track): String {
        val albumArtist = track.albumArtist.ifBlank { track.artist }
        return normalizeForSearch(track.album.ifBlank { UNKNOWN_ALBUM }) + "\u0000" + normalizeForSearch(albumArtist)
    }

    private fun buildAlbums(all: List<Track>): List<Album> {
        val groups = LinkedHashMap<String, MutableList<Track>>()
        for (track in all) {
            val key = albumKeyOf(track)
            groups.getOrPut(key) { mutableListOf() }.add(track)
        }
        return groups.map { (key, list) ->
            val sorted = list.sortedWith(
                compareBy<Track>(
                    { it.discNumber ?: 1 },
                    { it.trackNumber ?: Int.MAX_VALUE },
                    { it.title.lowercase(Locale.ROOT) },
                )
            )
            val first = sorted.first()
            val albumArtist = first.albumArtist.ifBlank { first.artist }
            val custom = customCoversView[key]
            Album(
                key = key,
                title = first.album.ifBlank { UNKNOWN_ALBUM },
                artist = albumArtist,
                albumArtist = albumArtist,
                year = sorted.firstNotNullOfOrNull { it.year },
                artPath = custom ?: sorted.firstNotNullOfOrNull { it.artPath },
                tracks = sorted,
            )
        }.sortedWith(
            compareBy<Album>({ it.title == UNKNOWN_ALBUM }, { it.title.lowercase(Locale.ROOT) }, { it.artist.lowercase(Locale.ROOT) })
        )
    }

    private fun buildArtists(all: List<Track>, albums: List<Album>): List<Artist> {
        val albumsByArtist = HashMap<String, MutableList<Album>>()
        for (album in albums) {
            val names = LinkedHashSet<String>()
            names.add(album.albumArtist)
            album.tracks.forEach { names.add(it.artist) }
            for (name in names) {
                if (name.isBlank()) continue
                albumsByArtist.getOrPut(name) { mutableListOf() }.add(album)
            }
        }
        return all.groupBy { it.artist.ifBlank { UNKNOWN_ARTIST } }
            .map { (name, list) ->
                val sortedTracks = list.sortedWith(
                    compareBy<Track>({ it.album.lowercase(Locale.ROOT) }, { it.discNumber ?: 1 }, { it.trackNumber ?: Int.MAX_VALUE }, { it.title.lowercase(Locale.ROOT) })
                )
                val artistAlbums = albumsByArtist[name].orEmpty().distinctBy { it.key }
                    .sortedWith(compareBy<Album>({ it.year ?: Int.MAX_VALUE }, { it.title.lowercase(Locale.ROOT) }))
                Artist(
                    name = name,
                    tracks = sortedTracks,
                    albums = artistAlbums,
                    artPath = artistAlbums.firstNotNullOfOrNull { it.artPath } ?: sortedTracks.firstNotNullOfOrNull { it.artPath },
                )
            }
            .sortedWith(compareBy<Artist>({ it.name == UNKNOWN_ARTIST }, { it.name.lowercase(Locale.ROOT) }))
    }

    private fun buildFolders(all: List<Track>): List<FolderInfo> =
        all.groupBy { it.folderPath }
            .map { (path, list) ->
                val sorted = list.sortedWith(
                    compareBy<Track>({ it.discNumber ?: 1 }, { it.trackNumber ?: Int.MAX_VALUE }, { it.fileName.lowercase(Locale.ROOT) })
                )
                FolderInfo(
                    path = path,
                    name = path.substringAfterLast('/').ifBlank { "Almacenamiento" },
                    tracks = sorted,
                    artPath = sorted.firstNotNullOfOrNull { it.artPath },
                )
            }
            .sortedWith(compareBy<FolderInfo>({ it.name.lowercase(Locale.ROOT) }, { it.path.lowercase(Locale.ROOT) }))

    companion object {
        private const val TAG = "SurcoLibrary"
        private const val MAX_RECENT = 24
        private const val MAX_HISTORY = 3000
        private const val MAX_SAVED_QUEUES = 40
        private const val MAX_RESTORED_PLAYLISTS = 1000
        private const val MAX_RESTORED_SMART = 200
        private const val MAX_RESTORED_TRACKS_PER_LIST = 20_000
    }
}

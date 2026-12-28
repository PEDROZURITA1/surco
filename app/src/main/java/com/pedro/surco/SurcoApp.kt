package com.pedro.surco

import android.app.Application
import com.pedro.surco.data.AudioOutputManager
import com.pedro.surco.data.DownloadRepository
import com.pedro.surco.data.LibraryRepository
import com.pedro.surco.data.LibraryScanner
import com.pedro.surco.data.PlaybackPrefs
import com.pedro.surco.data.ScrobbleRepository
import com.pedro.surco.data.SettingsStore
import com.pedro.surco.playback.AudioFxController
import com.pedro.surco.playback.EqualizerController
import com.pedro.surco.playback.PlaybackConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Petición de apertura que llega desde un atajo del escritorio o desde fuera de la app. */
sealed interface OpenRequest {
    data class Album(val key: String) : OpenRequest
    data class Playlist(val id: String) : OpenRequest
    data class SmartPlaylist(val id: String) : OpenRequest
    data class Mix(val id: String) : OpenRequest
    data class Folder(val path: String) : OpenRequest
    data object Stats : OpenRequest
    data object ShuffleAll : OpenRequest
}

class SurcoApp : Application() {

    lateinit var libraryRepository: LibraryRepository
        private set
    lateinit var libraryScanner: LibraryScanner
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var equalizerController: EqualizerController
        private set
    lateinit var audioFxController: AudioFxController
        private set
    lateinit var playbackPrefs: PlaybackPrefs
        private set
    lateinit var audioOutputManager: AudioOutputManager
        private set
    lateinit var downloadRepository: DownloadRepository
        private set
    lateinit var scrobbleRepository: ScrobbleRepository
        private set
    lateinit var playbackConnection: PlaybackConnection
        private set

    val openRequest = MutableStateFlow<OpenRequest?>(null)

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        libraryRepository = LibraryRepository(this)
        settingsStore = SettingsStore(this)
        libraryScanner = LibraryScanner(this, settingsStore)
        equalizerController = EqualizerController(this)
        audioFxController = AudioFxController(this)
        playbackPrefs = PlaybackPrefs(this)
        audioOutputManager = AudioOutputManager(this)
        downloadRepository = DownloadRepository(this)
        scrobbleRepository = ScrobbleRepository(this)
        appScope.launch(Dispatchers.IO) { libraryRepository.loadIfNeeded() }
        playbackConnection = PlaybackConnection(this)
    }

    fun requestOpen(request: OpenRequest) {
        openRequest.value = request
    }

    fun consumeOpenRequest(): OpenRequest? {
        val current = openRequest.value ?: return null
        openRequest.value = null
        return current
    }
}

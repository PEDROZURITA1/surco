package com.pedro.surco.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pedro.surco.SurcoApp
import com.pedro.surco.data.SmartContext
import com.pedro.surco.data.SmartPlaylists
import com.pedro.surco.hasNotificationPermission
import com.pedro.surco.hasStoragePermission
import com.pedro.surco.playback.SleepTimerMode
import com.pedro.surco.ui.components.AddToPlaylistSheet
import com.pedro.surco.ui.components.EmptyState
import com.pedro.surco.ui.components.MiniPlayer
import com.pedro.surco.ui.components.PlaylistNameDialog
import com.pedro.surco.ui.components.SleepTimerSheet
import com.pedro.surco.ui.components.SurcoBottomBar
import com.pedro.surco.ui.components.SurcoTopBar
import com.pedro.surco.ui.components.TrackInfoSheet
import com.pedro.surco.ui.components.TrackMenuSheet
import com.pedro.surco.ui.components.artFor
import com.pedro.surco.ui.screens.AlbumDetailScreen
import com.pedro.surco.ui.screens.ArtistDetailScreen
import com.pedro.surco.ui.screens.AudioOutputScreen
import com.pedro.surco.ui.screens.BackupScreen
import com.pedro.surco.ui.screens.BatchTagScreen
import com.pedro.surco.ui.screens.DownloadsScreen
import com.pedro.surco.ui.screens.EqualizerScreen
import com.pedro.surco.ui.screens.FolderDetailScreen
import com.pedro.surco.ui.screens.FolderPickerScreen
import com.pedro.surco.ui.screens.HomeScreen
import com.pedro.surco.ui.screens.LibraryScreen
import com.pedro.surco.ui.screens.LrcEditorScreen
import com.pedro.surco.ui.screens.MixDetailScreen
import com.pedro.surco.ui.screens.NowPlayingScreen
import com.pedro.surco.ui.screens.OnboardingScreen
import com.pedro.surco.ui.screens.PlaylistDetailScreen
import com.pedro.surco.ui.screens.PlaylistsScreen
import com.pedro.surco.ui.screens.ScrobbleSettingsScreen
import com.pedro.surco.ui.screens.SearchScreen
import com.pedro.surco.ui.screens.SettingsScreen
import com.pedro.surco.ui.screens.SmartDetailScreen
import com.pedro.surco.ui.screens.SmartPlaylistEditorScreen
import com.pedro.surco.ui.screens.StatsScreen
import com.pedro.surco.ui.screens.TagEditorScreen
import com.pedro.surco.ui.theme.Bg
import com.pedro.surco.ui.theme.Surface3
import com.pedro.surco.ui.theme.TextPrimary
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.ceil

@Composable
fun SurcoRoot(vm: SurcoViewModel = viewModel()) {
    val context = LocalContext.current
    val app = context.applicationContext as SurcoApp

    val onboardingDone by vm.onboardingDone.collectAsState()
    val navStack by vm.navStack.collectAsState()
    val library by vm.libraryState.collectAsState()
    val player by vm.playerState.collectAsState()
    val timer by vm.timerState.collectAsState()
    val ab by vm.playback.ab.collectAsState()
    val trackMenu by vm.trackMenu.collectAsState()
    val infoTrack by vm.infoTrack.collectAsState()
    val addToPlaylistTrack by vm.addToPlaylistTrack.collectAsState()
    val playlistDialog by vm.playlistDialog.collectAsState()
    val libraryTab by vm.libraryTab.collectAsState()
    val eqState by app.equalizerController.state.collectAsState()
    val settings by app.settingsStore.settings.collectAsState()
    val appliedReplayGain by app.audioFxController.applied.collectAsState()
    val preferredOutputId by app.settingsStore.preferredOutputId.collectAsState()
    val devices by app.audioOutputManager.devices.collectAsState()
    val musicFolder by vm.musicFolder.collectAsState()
    val scrobblePending by app.scrobbleRepository.pending.collectAsState()

    var hasStorage by remember { mutableStateOf(hasStoragePermission(context)) }
    var hasNotifications by remember { mutableStateOf(hasNotificationPermission(context)) }
    var showSleepTimer by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.messages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val legacyStorageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        // En Android 10 la escritura de etiquetas y descargas en Music/Surco necesita también
        // WRITE_EXTERNAL_STORAGE; en versiones posteriores se usa el acceso total a archivos.
        val authorized = result[Manifest.permission.WRITE_EXTERNAL_STORAGE] == true
        hasStorage = authorized || hasStoragePermission(context)
        vm.onPermissionStateChanged(hasStorage)
    }
    val storageSettingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        hasStorage = hasStoragePermission(context)
        vm.onPermissionStateChanged(hasStorage)
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifications = granted || hasNotificationPermission(context)
    }
    val m3uImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importM3u(uri)
    }

    fun requestStorage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            val launched = runCatching { storageSettingsLauncher.launch(intent) }.isSuccess
            if (!launched) {
                runCatching { storageSettingsLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
            }
        } else {
            legacyStorageLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                )
            )
        }
    }

    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun importM3uFile() {
        runCatching { m3uImportLauncher.launch(arrayOf("*/*")) }
            .onFailure { vm.toast("No hay un selector de archivos disponible") }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val storage = hasStoragePermission(context)
                hasStorage = storage
                hasNotifications = hasNotificationPermission(context)
                app.audioOutputManager.refresh()
                if (vm.onboardingDone.value) {
                    vm.onPermissionStateChanged(storage)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(onboardingDone, hasStorage) {
        if (onboardingDone) vm.onPermissionStateChanged(hasStorage)
    }

    val currentScreen = navStack.lastOrNull() ?: Screen.Home
    BackHandler(enabled = navStack.size > 1) { vm.pop() }

    // Temporizador: minutos restantes solo cuando el modo es por minutos.
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(timer.active, timer.endsAtElapsedMs, timer.mode) {
        while (timer.active && timer.mode == SleepTimerMode.MINUTES) {
            nowElapsed = SystemClock.elapsedRealtime()
            delay(1000L)
        }
    }
    val minutesLeft = if (timer.active && timer.mode == SleepTimerMode.MINUTES) {
        ceil((timer.endsAtElapsedMs - nowElapsed) / 60_000.0).toInt().coerceAtLeast(1)
    } else 0

    // Escala de interfaz elegida en Ajustes: se aplica a toda la densidad (dp y sp) para que
    // textos, botones y separaciones crezcan o se reduzcan a la vez.
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, settings.uiScale) {
        Density(density = baseDensity.density * settings.uiScale, fontScale = baseDensity.fontScale)
    }

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        if (!onboardingDone) {
            OnboardingScreen(
                hasStorage = hasStorage,
                hasNotifications = hasNotifications,
                onRequestStorage = ::requestStorage,
                onRequestNotifications = ::requestNotifications,
                onStart = { vm.completeOnboarding() },
            )
        } else {
            val currentTrack = player.trackId?.let { id -> library.tracks.firstOrNull { it.id == id } }
            val presentTrackIds = remember(library.tracks) { library.tracks.map { it.id }.toSet() }
            val isNowPlaying = currentScreen is Screen.NowPlaying
            val isRoot = currentScreen.isRootTab()
            val rootIndex = when (currentScreen) {
                Screen.Home -> 0
                Screen.Library -> 1
                Screen.Playlists -> 2
                Screen.Settings -> 3
                else -> 0
            }

            Box(Modifier.fillMaxSize().background(Bg)) {
                Column(Modifier.fillMaxSize()) {
                    // En pantallas secundarias sin reproductor visible nada más aplica el inset inferior,
                    // así que se reserva aquí el espacio de la barra de navegación.
                    val screenBottomInset = if (!isRoot && !isNowPlaying && !player.hasTrack) Modifier.navigationBarsPadding() else Modifier
                    Box(Modifier.weight(1f).fillMaxWidth().then(screenBottomInset)) {
                        when (val screen = currentScreen) {
                            Screen.Home -> HomeScreen(
                                library = library,
                                player = player,
                                hasStorage = hasStorage,
                                onToggleCurrent = { vm.playback.togglePlayPause() },
                                onPlayTracks = { tracks, index -> vm.play(tracks, index) },
                                onOpenPlayer = { vm.openNowPlaying() },
                                onOpenAlbum = { vm.push(Screen.AlbumDetail(it.key)) },
                                onOpenEqualizer = { vm.push(Screen.Equalizer) },
                                onOpenDownloads = { vm.push(Screen.Downloads) },
                                onOpenAudioOutput = { vm.push(Screen.AudioOutput) },
                                onOpenLibraryTracks = { vm.openLibraryTab(0) },
                                onOpenLibraryAlbums = { vm.openLibraryTab(1) },
                                onRescan = { vm.rescan() },
                                onRequestStorage = ::requestStorage,
                                onOpenMix = { vm.openMix(it.id) },
                                onOpenStats = { vm.push(Screen.Stats) },
                                onOpenScrobble = { vm.push(Screen.ScrobbleSettings) },
                                onOpenBackup = { vm.push(Screen.Backup) },
                                onOpenBatchTag = { vm.push(Screen.BatchTag) },
                            )

                            Screen.Library -> LibraryScreen(
                                library = library,
                                currentTrackId = player.trackId,
                                selectedTab = libraryTab,
                                onSelectTab = { vm.setLibraryTab(it) },
                                onOpenSearch = { vm.push(Screen.Search) },
                                onPlayTracks = { tracks, index -> vm.play(tracks, index) },
                                onShuffleTracks = { tracks -> vm.playShuffled(tracks) },
                                onTrackClick = { tracks, index -> vm.play(tracks, index) },
                                onTrackMore = { vm.openTrackMenu(it) },
                                onOpenAlbum = { vm.push(Screen.AlbumDetail(it.key)) },
                                onOpenArtist = { vm.push(Screen.ArtistDetail(it.name)) },
                                onOpenFolder = { vm.push(Screen.FolderDetail(it.path)) },
                            )

                            Screen.Playlists -> PlaylistsScreen(
                                library = library,
                                onCreatePlaylist = { vm.requestCreatePlaylist() },
                                onOpenPlaylist = { vm.push(Screen.PlaylistDetail(it)) },
                                onOpenSmart = { vm.push(Screen.SmartDetail(it)) },
                                onCreateSmart = { vm.requestCreateSmartPlaylist() },
                                onOpenMix = { vm.openMix(it) },
                                onLoadQueue = { vm.loadSavedQueue(it) },
                                onDeleteQueue = { vm.deleteSavedQueue(it) },
                                onImportM3u = ::importM3uFile,
                            )

                            Screen.Settings -> SettingsScreen(
                                library = library,
                                settings = settings,
                                eq = eqState,
                                preferredOutputId = preferredOutputId,
                                devices = devices,
                                scrobblePending = scrobblePending.size,
                                timer = timer,
                                minutesLeft = minutesLeft,
                                hasStorage = hasStorage,
                                hasNotifications = hasNotifications,
                                musicFolder = musicFolder,
                                onOpenEqualizer = { vm.push(Screen.Equalizer) },
                                onOpenAudioOutput = { vm.push(Screen.AudioOutput) },
                                onOpenDownloads = { vm.push(Screen.Downloads) },
                                onOpenFolderPicker = { vm.push(Screen.FolderPicker) },
                                onOpenSleepTimer = { showSleepTimer = true },
                                onRescan = { vm.rescan() },
                                onRequestStorage = ::requestStorage,
                                onRequestNotifications = ::requestNotifications,
                                onSetSkipSilence = { app.settingsStore.setSkipSilence(it) },
                                onSetFadeMs = { app.settingsStore.setFadeMs(it) },
                                onSetHeadsetClicks = { app.settingsStore.setHeadsetClicks(it) },
                                onSetLyricsInNotification = { app.settingsStore.setLyricsInNotification(it) },
                                onSetAmoled = { app.settingsStore.setAmoled(it) },
                                onSetUiScale = { app.settingsStore.setUiScale(it) },
                                onSetVisualizer = { app.settingsStore.setVisualizer(it) },
                                onSetAutoRescan = { app.settingsStore.setAutoRescan(it) },
                                onSetScrobbleBroadcast = { app.settingsStore.setScrobbleBroadcast(it) },
                                onSetLyricsOffset = { app.settingsStore.setLyricsOffsetMs(it) },
                                onResetTuning = { app.settingsStore.resetPlaybackTuning() },
                                onOpenStats = { vm.push(Screen.Stats) },
                                onOpenScrobble = { vm.push(Screen.ScrobbleSettings) },
                                onOpenBackup = { vm.push(Screen.Backup) },
                                onOpenBatchTag = { vm.push(Screen.BatchTag) },
                            )

                            is Screen.AlbumDetail -> {
                                val album = library.albums.firstOrNull { it.key == screen.key }
                                if (album != null) {
                                    AlbumDetailScreen(
                                        album = album,
                                        library = library,
                                        currentTrackId = player.trackId,
                                        hasCustomCover = app.libraryRepository.hasCustomCover(album.key),
                                        onBack = { vm.pop() },
                                        onPlayTracks = { tracks, index -> vm.play(tracks, index) },
                                        onShuffleTracks = { tracks -> vm.playShuffled(tracks) },
                                        onTrackClick = { tracks, index -> vm.play(tracks, index) },
                                        onTrackMore = { vm.openTrackMenu(it) },
                                        onOpenArtist = { vm.push(Screen.ArtistDetail(it)) },
                                        onSetCover = { bytes ->
                                            if (app.libraryRepository.setCustomCover(album.key, bytes)) {
                                                vm.toast("Carátula del álbum actualizada")
                                            } else {
                                                vm.toast("No se pudo guardar la carátula")
                                            }
                                        },
                                        onClearCover = {
                                            app.libraryRepository.clearCustomCover(album.key)
                                            vm.toast("Carátula personalizada quitada")
                                        },
                                        onMessage = { vm.toast(it) },
                                    )
                                } else {
                                    MissingScreen("Este álbum ya no está en tu biblioteca", vm::pop)
                                }
                            }

                            is Screen.ArtistDetail -> {
                                val artist = library.artists.firstOrNull { it.name == screen.name }
                                if (artist != null) {
                                    ArtistDetailScreen(
                                        artist = artist,
                                        library = library,
                                        currentTrackId = player.trackId,
                                        onBack = { vm.pop() },
                                        onPlayTracks = { tracks, index -> vm.play(tracks, index) },
                                        onShuffleTracks = { tracks -> vm.playShuffled(tracks) },
                                        onTrackClick = { tracks, index -> vm.play(tracks, index) },
                                        onTrackMore = { vm.openTrackMenu(it) },
                                        onOpenAlbum = { vm.push(Screen.AlbumDetail(it.key)) },
                                    )
                                } else {
                                    MissingScreen("Este artista ya no está en tu biblioteca", vm::pop)
                                }
                            }

                            is Screen.FolderDetail -> {
                                val folder = library.folders.firstOrNull { it.path == screen.path }
                                if (folder != null) {
                                    FolderDetailScreen(
                                        folder = folder,
                                        library = library,
                                        currentTrackId = player.trackId,
                                        onBack = { vm.pop() },
                                        onPlayTracks = { tracks, index -> vm.play(tracks, index) },
                                        onShuffleTracks = { tracks -> vm.playShuffled(tracks) },
                                        onTrackClick = { tracks, index -> vm.play(tracks, index) },
                                        onTrackMore = { vm.openTrackMenu(it) },
                                    )
                                } else {
                                    MissingScreen("Esta carpeta ya no está en tu biblioteca", vm::pop)
                                }
                            }

                            is Screen.PlaylistDetail -> PlaylistDetailScreen(
                                playlistId = screen.id,
                                library = library,
                                currentTrackId = player.trackId,
                                onBack = { vm.pop() },
                                onPlayTracks = { tracks, index -> vm.play(tracks, index) },
                                onShuffleTracks = { tracks -> vm.playShuffled(tracks) },
                                onTrackClick = { tracks, index -> vm.play(tracks, index) },
                                onTrackMore = { track, playlistId -> vm.openTrackMenu(track, playlistId) },
                                onRename = { vm.requestRenamePlaylist(it) },
                                onDelete = { vm.deletePlaylist(it) },
                                onGoToLibrary = { vm.selectTab(Screen.Playlists) },
                                onExportM3u = { uri, tracks, baseDir -> vm.exportM3u(uri, tracks, baseDir) },
                            )

                            is Screen.SmartDetail -> {
                                val smart = library.smartPlaylists.firstOrNull { it.id == screen.id }
                                if (smart != null) {
                                    val smartContext = SmartContext(
                                        favorites = library.favorites.toSet(),
                                        ratings = library.ratings,
                                        playCounts = library.playCounts,
                                        lastPlayedMs = library.lastPlayedMs,
                                    )
                                    val tracks = SmartPlaylists.evaluate(library.tracks, smart, smartContext)
                                    SmartDetailScreen(
                                        smart = smart,
                                        tracks = tracks,
                                        library = library,
                                        currentTrackId = player.trackId,
                                        onBack = { vm.pop() },
                                        onEdit = { vm.requestEditSmartPlaylist(smart) },
                                        onDelete = { vm.deleteSmartPlaylist(smart) },
                                        onPlayTracks = { list, index -> vm.play(list, index) },
                                        onShuffleTracks = { list -> vm.playShuffled(list) },
                                        onTrackClick = { list, index -> vm.play(list, index) },
                                        onTrackMore = { vm.openTrackMenu(it) },
                                        onGoToPlaylists = { vm.selectTab(Screen.Playlists) },
                                    )
                                } else {
                                    MissingScreen("Esta lista inteligente ya no existe", vm::pop)
                                }
                            }

                            is Screen.SmartPlaylistEditor -> {
                                val existing = screen.smartId?.let { id -> library.smartPlaylists.firstOrNull { it.id == id } }
                                if (screen.smartId == null || existing != null) {
                                    SmartPlaylistEditorScreen(
                                        existing = existing,
                                        onSave = { name, matchAll, rules, limit ->
                                            vm.saveSmartPlaylist(screen.smartId, name, matchAll, rules, limit)
                                        },
                                        onBack = { vm.pop() },
                                    )
                                } else {
                                    MissingScreen("Esta lista inteligente ya no existe", vm::pop)
                                }
                            }

                            is Screen.MixDetail -> {
                                val mix = library.mixes.firstOrNull { it.id == screen.id }
                                if (mix != null) {
                                    val mixTracks = remember(mix, library.tracks) {
                                        val byId = library.tracks.associateBy { it.id }
                                        mix.trackIds.mapNotNull { byId[it] }
                                    }
                                    MixDetailScreen(
                                        mix = mix,
                                        tracks = mixTracks,
                                        library = library,
                                        currentTrackId = player.trackId,
                                        onBack = { vm.pop() },
                                        onPlayTracks = { list, index -> vm.play(list, index) },
                                        onShuffleTracks = { list -> vm.playShuffled(list) },
                                        onTrackClick = { list, index -> vm.play(list, index) },
                                        onTrackMore = { vm.openTrackMenu(it) },
                                        onGoToHome = { vm.selectTab(Screen.Home) },
                                    )
                                } else {
                                    MissingScreen("Esta mezcla ya no está disponible", vm::pop)
                                }
                            }

                            Screen.Search -> SearchScreen(
                                library = library,
                                currentTrackId = player.trackId,
                                onBack = { vm.pop() },
                                onPlayTracks = { tracks, index -> vm.play(tracks, index) },
                                onTrackMore = { vm.openTrackMenu(it) },
                                onOpenAlbum = { vm.push(Screen.AlbumDetail(it.key)) },
                                onOpenArtist = { vm.push(Screen.ArtistDetail(it.name)) },
                            )

                            Screen.NowPlaying -> NowPlayingScreen(
                                player = player,
                                track = currentTrack,
                                artPath = currentTrack?.let { library.artFor(it) },
                                isFavorite = currentTrack?.let { library.isFavorite(it.id) } == true,
                                rating = currentTrack?.let { library.ratingOf(it.id) } ?: 0,
                                timer = timer,
                                ab = ab,
                                playback = vm.playback,
                                settings = settings,
                                appliedReplayGain = appliedReplayGain,
                                onBack = { vm.pop() },
                                onToggleFavorite = { currentTrack?.let { vm.toggleFavorite(it) } },
                                onSetRating = { value -> currentTrack?.let { vm.setRating(it, value) } },
                                onOpenSleepTimer = { showSleepTimer = true },
                                onEditTags = { vm.push(Screen.TagEditor(it.id)) },
                                onEditLyrics = { vm.push(Screen.LrcEditor(it.id)) },
                                onOpenEqualizer = { vm.push(Screen.Equalizer) },
                                onShowInfo = { vm.openTrackInfo(it) },
                                onSaveQueue = { name -> vm.saveCurrentQueue(name) },
                                onSetSpeed = { app.settingsStore.setSpeed(it) },
                                onSetPitch = { app.settingsStore.setPitchSemitones(it) },
                                onResetTuning = { app.settingsStore.resetPlaybackTuning() },
                                onSetLyricsOffset = { app.settingsStore.setLyricsOffsetMs(it) },
                            )

                            Screen.Equalizer -> EqualizerScreen(
                                controller = app.equalizerController,
                                fxController = app.audioFxController,
                                onBack = { vm.pop() },
                                onToast = { vm.toast(it) },
                                onOpenAudioOutput = { vm.push(Screen.AudioOutput) },
                            )

                            Screen.Stats -> StatsScreen(
                                library = library,
                                onBack = { vm.pop() },
                                onOpenArtist = { vm.push(Screen.ArtistDetail(it)) },
                                onPlayTracks = { tracks, index -> vm.play(tracks, index) },
                                onTrackMore = { vm.openTrackMenu(it) },
                                onGoToLibrary = { vm.openLibraryTab(0) },
                            )

                            Screen.ScrobbleSettings -> ScrobbleSettingsScreen(
                                repository = app.scrobbleRepository,
                                onBack = { vm.pop() },
                            )

                            Screen.Backup -> BackupScreen(
                                library = library,
                                scrobblePending = scrobblePending.size,
                                onExport = { vm.exportBackup(it) },
                                onImport = { vm.importBackup(it) },
                                onBack = { vm.pop() },
                            )

                            Screen.BatchTag -> BatchTagScreen(
                                library = library,
                                onApply = { folderPath, genre, albumArtist, year, comment, onResult ->
                                    vm.applyBatchTags(folderPath, genre, albumArtist, year, comment, onResult)
                                },
                                onBack = { vm.pop() },
                                onToast = { vm.toast(it) },
                            )

                            is Screen.LrcEditor -> {
                                val track = vm.library.findTrack(screen.trackId)
                                if (track != null) {
                                    LrcEditorScreen(
                                        track = track,
                                        player = player,
                                        onSave = { text -> vm.saveLyrics(track, text) },
                                        onBack = { vm.pop() },
                                        onToast = { vm.toast(it) },
                                    )
                                } else {
                                    MissingScreen("Esta pista ya no está en tu biblioteca", vm::pop)
                                }
                            }

                            Screen.FolderPicker -> FolderPickerScreen(
                                musicFolder = musicFolder,
                                scanner = app.libraryScanner,
                                onSelect = { vm.setMusicFolder(it) },
                                onBack = { vm.pop() },
                            )

                            Screen.AudioOutput -> AudioOutputScreen(
                                devices = devices,
                                preferredOutputId = preferredOutputId,
                                onSelect = { app.settingsStore.setPreferredOutputId(it) },
                                onRefresh = { app.audioOutputManager.refresh() },
                                onBack = { vm.pop() },
                            )

                            Screen.Downloads -> DownloadsScreen(
                                repository = app.downloadRepository,
                                musicFolder = musicFolder,
                                onDownloadFinished = { vm.rescan(silent = true) },
                                onPlayEntry = { entry ->
                                    val path = entry.localUri?.let { runCatching { Uri.parse(it).path }.getOrNull() }
                                    val found = path?.let { p -> library.tracks.firstOrNull { it.path == p } }
                                    val folder = musicFolder
                                    val outsideFolder = folder != null && path != null && run {
                                        val folderPath = File(folder).absolutePath.trimEnd(File.separatorChar) + File.separator
                                        !File(path).absolutePath.startsWith(folderPath)
                                    }
                                    when {
                                        found != null -> vm.playSingle(found)
                                        outsideFolder -> vm.toast("Esta descarga está fuera de la carpeta de música elegida. Cámbiala en Ajustes › Carpeta de música para verla en la biblioteca.")
                                        else -> {
                                            vm.rescan(silent = true)
                                            vm.toast("La pista se está añadiendo a la biblioteca; prueba en un momento")
                                        }
                                    }
                                },
                                onBack = { vm.pop() },
                            )

                            is Screen.TagEditor -> {
                                val track = vm.library.findTrack(screen.trackId)
                                if (track != null) {
                                    TagEditorScreen(
                                        track = track,
                                        onSave = { edit, cover, remove, callback ->
                                            vm.saveTags(track, edit, cover, remove, callback)
                                        },
                                        onBack = { vm.pop() },
                                        onMessage = { vm.toast(it) },
                                    )
                                } else {
                                    MissingScreen("Esta pista ya no está en tu biblioteca", vm::pop)
                                }
                            }
                        }
                    }

                    if (!isNowPlaying) {
                        val miniModifier = if (isRoot) Modifier else Modifier.navigationBarsPadding()
                        Column(miniModifier) {
                            MiniPlayer(
                                player = player,
                                artPath = currentTrack?.let { library.artFor(it) },
                                onOpen = { vm.openNowPlaying() },
                                onToggle = { vm.playback.togglePlayPause() },
                                onNext = { vm.playback.next() },
                            )
                        }
                    }

                    if (isRoot) {
                        SurcoBottomBar(
                            selectedIndex = rootIndex,
                            onSelect = { index ->
                                when (index) {
                                    0 -> vm.selectTab(Screen.Home)
                                    1 -> vm.selectTab(Screen.Library)
                                    2 -> vm.selectTab(Screen.Playlists)
                                    else -> vm.selectTab(Screen.Settings)
                                }
                            },
                        )
                    }
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(
                            start = 12.dp,
                            end = 12.dp,
                            bottom = when {
                                isNowPlaying -> 18.dp
                                isRoot && player.hasTrack -> 148.dp
                                isRoot -> 72.dp
                                player.hasTrack -> 84.dp
                                else -> 18.dp
                            },
                        ),
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(16.dp),
                        containerColor = Surface3,
                        contentColor = TextPrimary,
                        actionColor = com.pedro.surco.ui.theme.Copper,
                        dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Hojas y diálogos globales
            trackMenu?.let { request ->
                val closeMenu = {
                    vm.closeTrackMenu()
                    Unit
                }
                TrackMenuSheet(
                    request = request,
                    isFavorite = library.isFavorite(request.track.id),
                    rating = library.ratingOf(request.track.id),
                    artPath = library.artFor(request.track),
                    onDismiss = vm::closeTrackMenu,
                    onPlayNow = {
                        vm.closeTrackMenu()
                        vm.playSingle(request.track)
                    },
                    onPlayNext = {
                        vm.closeTrackMenu()
                        vm.playback.playNext(request.track)
                        vm.toast("Se reproducirá a continuación")
                    },
                    onAddToQueue = {
                        vm.closeTrackMenu()
                        vm.playback.addToQueue(request.track)
                        vm.toast("Añadida a la cola")
                    },
                    onAddToPlaylist = { vm.openAddToPlaylist(request.track) },
                    onToggleFavorite = {
                        vm.closeTrackMenu()
                        vm.toggleFavorite(request.track)
                    },
                    onSetRating = { value ->
                        vm.setRating(request.track, value)
                    },
                    onEditTags = {
                        closeMenu()
                        vm.push(Screen.TagEditor(request.track.id))
                    },
                    onEditLyrics = {
                        closeMenu()
                        vm.push(Screen.LrcEditor(request.track.id))
                    },
                    onShowInfo = { vm.openTrackInfo(request.track) },
                    onRemoveFromPlaylist = {
                        val playlistId = request.fromPlaylistId
                        closeMenu()
                        if (playlistId != null) vm.removeFromPlaylist(playlistId, request.track)
                    },
                )
            }

            addToPlaylistTrack?.let { track ->
                AddToPlaylistSheet(
                    track = track,
                    playlists = library.playlists,
                    presentTrackIds = presentTrackIds,
                    onSelect = { playlist ->
                        vm.addToPlaylist(playlist, track)
                        vm.closeAddToPlaylist()
                    },
                    onCreateNew = {
                        vm.closeAddToPlaylist()
                        vm.requestCreatePlaylist(addTrackId = track.id)
                    },
                    onDismiss = vm::closeAddToPlaylist,
                )
            }

            playlistDialog?.let { dialog ->
                PlaylistNameDialog(
                    state = dialog,
                    onConfirm = vm::confirmPlaylistDialog,
                    onDismiss = vm::dismissPlaylistDialog,
                )
            }

            infoTrack?.let { track ->
                TrackInfoSheet(
                    track = track,
                    artPath = library.artFor(track),
                    rating = library.ratingOf(track.id),
                    playCount = library.playCountOf(track.id),
                    lastPlayedMs = library.lastPlayedMs[track.id],
                    onDismiss = vm::closeTrackInfo,
                )
            }

            if (showSleepTimer) {
                SleepTimerSheet(
                    state = timer,
                    minutesLeft = minutesLeft,
                    onMinutes = { minutes ->
                        vm.playback.setSleepTimer(minutes)
                        vm.toast("Temporizador: $minutes minutos")
                        showSleepTimer = false
                    },
                    onEndOfTrack = {
                        vm.playback.setSleepTimerEndOfTrack()
                        vm.toast("Se pausará al final de la pista")
                        showSleepTimer = false
                    },
                    onEndOfAlbum = {
                        vm.playback.setSleepTimerEndOfAlbum()
                        vm.toast("Se pausará al final del álbum")
                        showSleepTimer = false
                    },
                    onTracks = { count ->
                        vm.playback.setSleepTimerTracks(count)
                        vm.toast("Se pausará tras $count ${if (count == 1) "pista" else "pistas"}")
                        showSleepTimer = false
                    },
                    onCancelTimer = {
                        vm.playback.cancelSleepTimer()
                        vm.toast("Temporizador desactivado")
                        showSleepTimer = false
                    },
                    onDismiss = { showSleepTimer = false },
                )
            }
        }
    }
}

@Composable
private fun MissingScreen(message: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(title = "Surco", onBack = onBack)
        EmptyState(
            icon = Icons.Rounded.LibraryMusic,
            title = "Contenido no disponible",
            message = message,
            modifier = Modifier.padding(top = 40.dp),
        )
    }
}

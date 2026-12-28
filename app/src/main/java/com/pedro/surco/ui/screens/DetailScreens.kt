package com.pedro.surco.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.Album
import com.pedro.surco.data.Artist
import com.pedro.surco.data.FAVORITES_PLAYLIST_ID
import com.pedro.surco.data.FolderInfo
import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.data.Mix
import com.pedro.surco.data.Playlist
import com.pedro.surco.data.SmartPlaylist
import com.pedro.surco.data.SmartPlaylists
import com.pedro.surco.data.Track
import com.pedro.surco.data.formatTotalDuration
import com.pedro.surco.ui.components.AlbumCard
import com.pedro.surco.ui.components.CoverArt
import com.pedro.surco.ui.components.EmptyState
import com.pedro.surco.ui.components.HiResChip
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.PillStyle
import com.pedro.surco.ui.components.SurcoChip
import com.pedro.surco.ui.components.SurcoIconButton
import com.pedro.surco.ui.components.SurcoTopBar
import com.pedro.surco.ui.components.TrackRow
import com.pedro.surco.ui.components.artFor
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.CopperBright
import com.pedro.surco.ui.theme.Danger
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Sage
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.Surface3
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun PlayShuffleButtons(
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PillButton(
            text = "Reproducir",
            onClick = onPlay,
            icon = Icons.Rounded.PlayArrow,
            modifier = Modifier.weight(1f),
            height = 46.dp,
        )
        PillButton(
            text = "Aleatorio",
            onClick = onShuffle,
            icon = Icons.Rounded.Shuffle,
            style = PillStyle.Tonal,
            modifier = Modifier.weight(1f),
            height = 46.dp,
        )
    }
}

@Composable
fun AlbumDetailScreen(
    album: Album,
    library: LibraryUiState,
    currentTrackId: String?,
    hasCustomCover: Boolean,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onTrackClick: (List<Track>, Int) -> Unit,
    onTrackMore: (Track) -> Unit,
    onOpenArtist: (String) -> Unit,
    onSetCover: (ByteArray) -> Unit,
    onClearCover: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val count = album.tracks.size
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val data = input.readBytes()
                        if (data.size > 25 * 1024 * 1024) null else data
                    }
                }.getOrNull()
            }
            if (bytes != null && bytes.isNotEmpty()) {
                onSetCover(bytes)
            } else {
                onMessage("No se pudo leer la imagen elegida")
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(
            title = "Álbum",
            onBack = onBack,
            actions = {
                if (album.hasHiRes) {
                    Box(Modifier.padding(end = 12.dp)) { HiResChip() }
                }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            item(key = "cover") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 56.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(Brush.linearGradient(listOf(Surface3, Surface1)))
                            .padding(10.dp),
                    ) {
                        CoverArt(album.artPath, 272.dp, corner = 20.dp, modifier = Modifier.align(Alignment.Center))
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = album.artist,
                        style = MaterialTheme.typography.titleMedium,
                        color = Copper,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onOpenArtist(album.artist) }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    val meta = buildList {
                        album.year?.let { add(it.toString()) }
                        add("$count ${if (count == 1) "pista" else "pistas"}")
                        add(formatTotalDuration(album.durationMs))
                    }.joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SurcoChip(
                            text = if (hasCustomCover) "Cambiar carátula" else "Elegir carátula",
                            selected = false,
                            onClick = {
                                runCatching { pickCover.launch("image/*") }
                                    .onFailure { onMessage("No hay un selector de imágenes disponible") }
                            },
                        )
                        if (hasCustomCover) {
                            SurcoChip(
                                text = "Quitar carátula",
                                selected = false,
                                onClick = onClearCover,
                            )
                        }
                    }
                    if (hasCustomCover) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Este álbum usa una carátula personalizada guardada en el teléfono. No se modifica el archivo FLAC.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp),
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
            item(key = "actions") {
                PlayShuffleButtons(
                    onPlay = { onPlayTracks(album.tracks, 0) },
                    onShuffle = { onShuffleTracks(album.tracks) },
                )
                Spacer(Modifier.height(14.dp))
            }
            itemsIndexed(album.tracks, key = { _, track -> track.id }) { index, track ->
                val isMultiDisc = (album.tracks.mapNotNull { it.discNumber }.distinct().size > 1)
                val prevDisc = album.tracks.getOrNull(index - 1)?.discNumber ?: 1
                val thisDisc = track.discNumber ?: 1
                if (isMultiDisc && index > 0 && thisDisc != prevDisc) {
                    Text(
                        text = "Disco $thisDisc",
                        style = MaterialTheme.typography.labelLarge,
                        color = Copper,
                        modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                TrackRow(
                    track = track,
                    onClick = { onTrackClick(album.tracks, index) },
                    onMore = { onTrackMore(track) },
                    isCurrent = track.id == currentTrackId,
                    leadingNumber = track.trackNumber ?: (index + 1),
                    showArt = false,
                    showAlbum = false,
                    artPath = library.artFor(track),
                    favorite = library.isFavorite(track.id),
                    rating = library.ratingOf(track.id),
                )
            }
        }
    }
}

@Composable
fun ArtistDetailScreen(
    artist: Artist,
    library: LibraryUiState,
    currentTrackId: String?,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onTrackClick: (List<Track>, Int) -> Unit,
    onTrackMore: (Track) -> Unit,
    onOpenAlbum: (Album) -> Unit,
) {
    val count = artist.tracks.size
    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(title = "Artista", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            item(key = "header") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(124.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Surface3, Surface1)))
                            .padding(5.dp),
                    ) {
                        CoverArt(artist.artPath, 114.dp, shape = CircleShape, modifier = Modifier.align(Alignment.Center))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = "$count ${if (count == 1) "pista" else "pistas"} · ${artist.albumCount} ${if (artist.albumCount == 1) "álbum" else "álbumes"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(18.dp))
                }
            }
            item(key = "actions") {
                PlayShuffleButtons(
                    onPlay = { onPlayTracks(artist.tracks, 0) },
                    onShuffle = { onShuffleTracks(artist.tracks) },
                )
                Spacer(Modifier.height(8.dp))
            }
            if (artist.albums.isNotEmpty()) {
                item(key = "albums_header") {
                    Text(
                        text = "Álbumes",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 12.dp),
                    )
                }
                item(key = "albums_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(artist.albums, key = { it.key }) { album ->
                            AlbumCard(album = album, onClick = { onOpenAlbum(album) }, width = 140.dp)
                        }
                    }
                }
            }
            item(key = "tracks_header") {
                Text(
                    text = "Pistas",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 6.dp),
                )
            }
            itemsIndexed(artist.tracks, key = { _, track -> track.id }) { index, track ->
                TrackRow(
                    track = track,
                    onClick = { onTrackClick(artist.tracks, index) },
                    onMore = { onTrackMore(track) },
                    isCurrent = track.id == currentTrackId,
                    artPath = library.artFor(track),
                    favorite = library.isFavorite(track.id),
                    rating = library.ratingOf(track.id),
                )
            }
        }
    }
}

@Composable
fun FolderDetailScreen(
    folder: FolderInfo,
    library: LibraryUiState,
    currentTrackId: String?,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onTrackClick: (List<Track>, Int) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    val count = folder.tracks.size
    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(title = "Carpeta", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Surface2)
                            .border(1.dp, Outline, RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = Copper, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = folder.path,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "$count ${if (count == 1) "pista" else "pistas"} · ${formatTotalDuration(folder.tracks.sumOf { it.durationMs })}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Copper,
                        )
                    }
                }
            }
            item(key = "actions") {
                PlayShuffleButtons(
                    onPlay = { onPlayTracks(folder.tracks, 0) },
                    onShuffle = { onShuffleTracks(folder.tracks) },
                )
                Spacer(Modifier.height(14.dp))
            }
            itemsIndexed(folder.tracks, key = { _, track -> track.id }) { index, track ->
                TrackRow(
                    track = track,
                    onClick = { onTrackClick(folder.tracks, index) },
                    onMore = { onTrackMore(track) },
                    isCurrent = track.id == currentTrackId,
                    showAlbum = false,
                    subtitleOverride = "${track.artist} · ${track.fileName}",
                    artPath = library.artFor(track),
                    favorite = library.isFavorite(track.id),
                    rating = library.ratingOf(track.id),
                )
            }
        }
    }
}

@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    library: LibraryUiState,
    currentTrackId: String?,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onTrackClick: (List<Track>, Int) -> Unit,
    onTrackMore: (Track, String?) -> Unit,
    onRename: (Playlist) -> Unit,
    onDelete: (Playlist) -> Unit,
    onGoToLibrary: () -> Unit,
    onExportM3u: (Uri, List<Track>, String?) -> Unit,
) {
    val isFavorites = playlistId == FAVORITES_PLAYLIST_ID
    val playlist: Playlist? = remember(playlistId, library.playlists) {
        library.playlists.firstOrNull { it.id == playlistId }
    }
    val trackIds = remember(playlistId, playlist?.trackIds, library.favorites) {
        if (isFavorites) library.favorites else playlist?.trackIds.orEmpty()
    }
    val tracks = remember(trackIds, library.tracks) {
        val map = library.tracks.associateBy { it.id }
        trackIds.mapNotNull { map[it] }
    }
    val title = if (isFavorites) "Favoritos" else playlist?.name ?: "Lista"
    val totalMs = tracks.sumOf { it.durationMs }
    val art = remember(tracks, library.albums) { tracks.firstNotNullOfOrNull { library.artFor(it) } ?: tracks.firstNotNullOfOrNull { it.artPath } }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        if (uri != null) onExportM3u(uri, tracks, null)
    }

    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(
            title = title,
            onBack = onBack,
            actions = {
                if (tracks.isNotEmpty()) {
                    SurcoIconButton(
                        icon = Icons.Rounded.UploadFile,
                        contentDescription = "Exportar lista M3U",
                        onClick = {
                            val safe = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "lista" }
                            runCatching { exportLauncher.launch("$safe.m3u") }
                        },
                        tint = TextSecondary,
                    )
                }
                if (!isFavorites && playlist != null) {
                    SurcoIconButton(Icons.Rounded.Edit, "Renombrar lista", { onRename(playlist) }, tint = TextSecondary)
                    SurcoIconButton(Icons.Rounded.DeleteOutline, "Eliminar lista", { onDelete(playlist) }, tint = TextSecondary)
                }
            },
        )
        if (!isFavorites && playlist == null) {
            EmptyState(
                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                title = "Esta lista ya no existe",
                message = "Es posible que la hayas eliminado. Vuelve a Listas para ver las que tienes.",
                actionText = "Ver mis listas",
                onAction = onGoToLibrary,
                modifier = Modifier.padding(top = 40.dp),
            )
            return@Column
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            item(key = "header") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                Brush.linearGradient(
                                    if (isFavorites) listOf(Copper.copy(alpha = 0.32f), Surface1)
                                    else listOf(Surface3, Surface1)
                                )
                            ),
                    ) {
                        if (art != null) {
                            CoverArt(art, 112.dp, corner = 22.dp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp))
                        } else {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = 16.dp)
                                    .size(96.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Surface2),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isFavorites) Icons.Rounded.Favorite else Icons.AutoMirrored.Rounded.PlaylistPlay,
                                    contentDescription = null,
                                    tint = Copper,
                                    modifier = Modifier.size(40.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(start = 142.dp, end = 18.dp),
                        ) {
                            Overline(if (isFavorites) "Tus favoritas" else "Lista")
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = "${tracks.size} ${if (tracks.size == 1) "pista" else "pistas"} · ${formatTotalDuration(totalMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (tracks.isNotEmpty()) {
                        PlayShuffleButtons(
                            onPlay = { onPlayTracks(tracks, 0) },
                            onShuffle = { onShuffleTracks(tracks) },
                            modifier = Modifier.padding(horizontal = 0.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Mantén pulsado el menú de una pista para quitarla de esta lista. El icono de compartir de arriba exporta un archivo M3U.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
            }
            if (tracks.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = if (isFavorites) Icons.Rounded.Favorite else Icons.AutoMirrored.Rounded.PlaylistPlay,
                        title = if (isFavorites) "Aún no tienes favoritos" else "La lista está vacía",
                        message = if (isFavorites) {
                            "Toca el corazón en el reproductor o usa el menú de una pista para marcarla como favorita."
                        } else {
                            "Usa el menú «Más opciones» de cualquier pista y elige «Añadir a una lista»."
                        },
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            } else {
                itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                    TrackRow(
                        track = track,
                        onClick = { onTrackClick(tracks, index) },
                        onMore = { onTrackMore(track, if (isFavorites) null else playlistId) },
                        isCurrent = track.id == currentTrackId,
                        leadingNumber = index + 1,
                        showArt = false,
                        artPath = library.artFor(track),
                        favorite = library.isFavorite(track.id),
                        rating = library.ratingOf(track.id),
                    )
                }
            }
        }
    }
}

@Composable
fun SmartDetailScreen(
    smart: SmartPlaylist,
    tracks: List<Track>,
    library: LibraryUiState,
    currentTrackId: String?,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onTrackClick: (List<Track>, Int) -> Unit,
    onTrackMore: (Track) -> Unit,
    onGoToPlaylists: () -> Unit,
) {
    val totalMs = tracks.sumOf { it.durationMs }
    val summary = remember(smart) { SmartPlaylists.describe(smart) }
    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(
            title = smart.name,
            subtitle = "Lista inteligente",
            onBack = onBack,
            actions = {
                SurcoIconButton(Icons.Rounded.Edit, "Editar reglas", onEdit, tint = TextSecondary)
                SurcoIconButton(Icons.Rounded.DeleteOutline, "Eliminar lista inteligente", onDelete, tint = TextSecondary)
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            item(key = "header") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Brush.linearGradient(listOf(Copper.copy(alpha = 0.26f), Surface1, Surface1)))
                            .border(1.dp, Copper.copy(alpha = 0.25f), RoundedCornerShape(24.dp))
                            .padding(18.dp),
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(15.dp))
                                        .background(Copper),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = com.pedro.surco.ui.theme.OnCopper, modifier = Modifier.size(24.dp))
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Overline(if (smart.matchAll) "Cumple todas las reglas" else "Cumple alguna regla")
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${tracks.size} ${if (tracks.size == 1) "pista" else "pistas"} · ${formatTotalDuration(totalMs)}",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = TextPrimary,
                                    )
                                }
                            }
                            if (summary.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                Text(summary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            if (smart.limit > 0) {
                                Spacer(Modifier.height(6.dp))
                                Text("Límite: ${smart.limit} pistas", style = MaterialTheme.typography.bodySmall, color = Copper, maxLines = 2)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Se recalcula sola cada vez que cambia tu biblioteca, tus favoritos o tus reproducciones.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (tracks.isNotEmpty()) {
                        PlayShuffleButtons(
                            onPlay = { onPlayTracks(tracks, 0) },
                            onShuffle = { onShuffleTracks(tracks) },
                            modifier = Modifier.padding(horizontal = 0.dp),
                        )
                    }
                }
            }
            if (tracks.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Ninguna pista cumple las reglas",
                        message = "Prueba a suavizar alguna condición o edita la lista para cambiar los filtros. Las reglas nuevas se aplican al instante.",
                        actionText = "Editar reglas",
                        onAction = onEdit,
                        secondaryText = "Volver a Listas",
                        onSecondary = onGoToPlaylists,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            } else {
                itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                    TrackRow(
                        track = track,
                        onClick = { onTrackClick(tracks, index) },
                        onMore = { onTrackMore(track) },
                        isCurrent = track.id == currentTrackId,
                        leadingNumber = index + 1,
                        showArt = false,
                        artPath = library.artFor(track),
                        favorite = library.isFavorite(track.id),
                        rating = library.ratingOf(track.id),
                    )
                }
            }
        }
    }
}

@Composable
fun MixDetailScreen(
    mix: Mix,
    tracks: List<Track>,
    library: LibraryUiState,
    currentTrackId: String?,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onTrackClick: (List<Track>, Int) -> Unit,
    onTrackMore: (Track) -> Unit,
    onGoToHome: () -> Unit,
) {
    val totalMs = tracks.sumOf { it.durationMs }
    val art = remember(tracks, library.albums) { tracks.firstNotNullOfOrNull { library.artFor(it) } ?: tracks.firstNotNullOfOrNull { it.artPath } }
    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(title = "Mezcla", subtitle = mix.title, onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            item(key = "header") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Brush.linearGradient(listOf(Surface3, Surface1)))
                            .padding(16.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (art != null) {
                                CoverArt(art, 92.dp, corner = 20.dp)
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(92.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Copper.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Copper, modifier = Modifier.size(34.dp))
                                }
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Overline("Mezcla automática")
                                Spacer(Modifier.height(4.dp))
                                Text(mix.title, style = MaterialTheme.typography.headlineSmall, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${tracks.size} ${if (tracks.size == 1) "pista" else "pistas"} · ${formatTotalDuration(totalMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(mix.subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Spacer(Modifier.height(16.dp))
                    if (tracks.isNotEmpty()) {
                        PlayShuffleButtons(
                            onPlay = { onPlayTracks(tracks, 0) },
                            onShuffle = { onShuffleTracks(tracks) },
                            modifier = Modifier.padding(horizontal = 0.dp),
                        )
                    }
                }
            }
            if (tracks.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Esta mezcla está vacía por ahora",
                        message = "Se llena sola a medida que escuchas, marcas favoritos o añades pistas nuevas. Vuelve más tarde o explora tu biblioteca.",
                        actionText = "Ir a Inicio",
                        onAction = onGoToHome,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            } else {
                itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                    TrackRow(
                        track = track,
                        onClick = { onTrackClick(tracks, index) },
                        onMore = { onTrackMore(track) },
                        isCurrent = track.id == currentTrackId,
                        leadingNumber = index + 1,
                        showArt = false,
                        artPath = library.artFor(track),
                        favorite = library.isFavorite(track.id),
                        rating = library.ratingOf(track.id),
                    )
                }
            }
        }
    }
}

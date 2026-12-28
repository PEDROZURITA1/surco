package com.pedro.surco.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.Album
import com.pedro.surco.data.Artist
import com.pedro.surco.data.FolderInfo
import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.data.Track
import com.pedro.surco.data.formatTotalDuration
import com.pedro.surco.ui.components.CoverArt
import com.pedro.surco.ui.components.EmptyState
import com.pedro.surco.ui.components.HiResChip
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.PillStyle
import com.pedro.surco.ui.components.SurcoChip
import com.pedro.surco.ui.components.SurcoIconButton
import com.pedro.surco.ui.components.SurcoRow
import com.pedro.surco.ui.components.TrackRow
import com.pedro.surco.ui.components.artFor
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.OnCopper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary

private val libraryTabs = listOf("Pistas", "Álbumes", "Artistas", "Carpetas")

@Composable
fun LibraryScreen(
    library: LibraryUiState,
    currentTrackId: String?,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onOpenSearch: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onTrackClick: (List<Track>, Int) -> Unit,
    onTrackMore: (Track) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onOpenFolder: (FolderInfo) -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Biblioteca", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (library.isEmpty) "Sin pistas todavía" else "${library.tracks.size} ${if (library.tracks.size == 1) "pista" else "pistas"} · ${library.albums.size} ${if (library.albums.size == 1) "álbum" else "álbumes"} · ${formatTotalDuration(library.totalDurationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SurcoIconButton(Icons.Rounded.Search, "Buscar", onOpenSearch)
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            libraryTabs.forEachIndexed { index, label ->
                SurcoChip(
                    text = label,
                    selected = selectedTab == index,
                    onClick = { onSelectTab(index) },
                )
            }
        }

        when {
            library.isEmpty -> EmptyState(
                icon = Icons.Rounded.LibraryMusic,
                title = "Nada por aquí todavía",
                message = "Cuando escanees tu música, las pistas, álbumes, artistas y carpetas aparecerán en esta sección.",
                modifier = Modifier.padding(top = 30.dp),
            )
            selectedTab == 0 -> TracksTab(
                library = library,
                tracks = library.tracks,
                currentTrackId = currentTrackId,
                onPlayTracks = onPlayTracks,
                onShuffleTracks = onShuffleTracks,
                onTrackClick = onTrackClick,
                onTrackMore = onTrackMore,
            )
            selectedTab == 1 -> AlbumsTab(library.albums, onOpenAlbum)
            selectedTab == 2 -> ArtistsTab(library.artists, onOpenArtist)
            else -> FoldersTab(library.folders, onOpenFolder)
        }
    }
}

@Composable
private fun TracksTab(
    library: LibraryUiState,
    tracks: List<Track>,
    currentTrackId: String?,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onTrackClick: (List<Track>, Int) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item(key = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PillButton(
                    text = "Reproducir todo",
                    onClick = { onPlayTracks(tracks, 0) },
                    icon = Icons.Rounded.PlayArrow,
                    modifier = Modifier.weight(1f),
                    height = 44.dp,
                )
                PillButton(
                    text = "Aleatorio",
                    onClick = { onShuffleTracks(tracks) },
                    icon = Icons.Rounded.Shuffle,
                    style = PillStyle.Tonal,
                    modifier = Modifier.weight(1f),
                    height = 44.dp,
                )
            }
        }
        itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
            TrackRow(
                track = track,
                onClick = { onTrackClick(tracks, index) },
                onMore = { onTrackMore(track) },
                isCurrent = track.id == currentTrackId,
                artPath = library.artFor(track),
                favorite = library.isFavorite(track.id),
                rating = library.ratingOf(track.id),
            )
        }
    }
}

@Composable
private fun AlbumsTab(albums: List<Album>, onOpenAlbum: (Album) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(albums, key = { it.key }) { album ->
            AlbumGridCard(album = album, onClick = { onOpenAlbum(album) })
        }
    }
}

@Composable
private fun AlbumGridCard(album: Album, onClick: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cover = maxWidth
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
        ) {
            Box {
                CoverArt(album.artPath, cover, corner = 18.dp, modifier = Modifier.fillMaxWidth())
                if (album.hasHiRes) {
                    Box(Modifier.align(Alignment.TopStart).padding(8.dp)) {
                        HiResChip()
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(
                text = album.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    append(album.artist)
                    album.year?.let { append(" · "); append(it) }
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ArtistsTab(artists: List<Artist>, onOpenArtist: (Artist) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
    ) {
        items(artists, key = { it.name }) { artist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenArtist(artist) }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverArt(artist.artPath, 54.dp, shape = CircleShape)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    val count = artist.tracks.size
                    Text(
                        text = "$count ${if (count == 1) "pista" else "pistas"} · ${artist.albumCount} ${if (artist.albumCount == 1) "álbum" else "álbumes"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun FoldersTab(folders: List<FolderInfo>, onOpenFolder: (FolderInfo) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
    ) {
        items(folders, key = { it.path }) { folder ->
            val count = folder.tracks.size
            SurcoRow(
                icon = Icons.Rounded.Folder,
                title = folder.name,
                subtitle = "${folder.path} · $count ${if (count == 1) "pista" else "pistas"}",
                onClick = { onOpenFolder(folder) },
            )
        }
    }
}

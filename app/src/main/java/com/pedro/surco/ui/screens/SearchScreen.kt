package com.pedro.surco.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.Album
import com.pedro.surco.data.Artist
import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.data.Track
import com.pedro.surco.data.normalizeForSearch
import com.pedro.surco.ui.components.AlbumCard
import com.pedro.surco.ui.components.CoverArt
import com.pedro.surco.ui.components.EmptyState
import com.pedro.surco.ui.components.TrackRow
import com.pedro.surco.ui.components.artFor
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary

@Composable
fun SearchScreen(
    library: LibraryUiState,
    currentTrackId: String?,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onTrackMore: (Track) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val terms = remember(query) {
        normalizeForSearch(query).split(' ').filter { it.isNotBlank() }
    }
    val trackResults = remember(terms, library.tracks) {
        if (terms.isEmpty()) emptyList()
        else library.tracks.asSequence().filter { track ->
            val haystack = normalizeForSearch("${track.title} ${track.artist} ${track.album} ${track.albumArtist} ${track.fileName}")
            terms.all { it in haystack }
        }.take(60).toList()
    }
    val albumResults = remember(terms, library.albums) {
        if (terms.isEmpty()) emptyList()
        else library.albums.asSequence().filter { album ->
            val haystack = normalizeForSearch("${album.title} ${album.artist}")
            terms.all { it in haystack }
        }.take(10).toList()
    }
    val artistResults = remember(terms, library.artists) {
        if (terms.isEmpty()) emptyList()
        else library.artists.asSequence().filter { artist ->
            val haystack = normalizeForSearch(artist.name)
            terms.all { it in haystack }
        }.take(8).toList()
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(46.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = TextPrimary)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Surface1)
                    .border(1.dp, if (query.isNotBlank()) Copper.copy(alpha = 0.5f) else Outline, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Copper, modifier = Modifier.size(21.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Canciones, álbumes, artistas…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextMuted,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { if (it.length <= 80) query = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = TextPrimary,
                            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                            fontWeight = FontWeight.Medium,
                        ),
                        cursorBrush = SolidColor(Copper),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Borrar búsqueda",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { query = "" }
                            .padding(4.dp),
                    )
                }
            }
        }

        when {
            terms.isEmpty() -> EmptyState(
                icon = Icons.Rounded.Search,
                title = "¿Qué quieres escuchar?",
                message = "Escribe el nombre de una canción, un álbum o un artista. La búsqueda ignora tildes y mayúsculas y funciona sin conexión.",
                modifier = Modifier.padding(top = 40.dp),
            )
            trackResults.isEmpty() && albumResults.isEmpty() && artistResults.isEmpty() -> EmptyState(
                icon = Icons.Rounded.SearchOff,
                title = "Sin resultados",
                message = "No hay nada en tu biblioteca que coincida con «${query.trim()}».",
                modifier = Modifier.padding(top = 40.dp),
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 20.dp),
            ) {
                if (artistResults.isNotEmpty()) {
                    item(key = "artists_header") {
                        Text(
                            text = "Artistas",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 6.dp),
                        )
                    }
                    items(artistResults, key = { "artist_${it.name}" }) { artist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenArtist(artist) }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverArt(artist.artPath, 44.dp, shape = CircleShape)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(artist.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${artist.tracks.size} ${if (artist.tracks.size == 1) "pista" else "pistas"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }
                if (albumResults.isNotEmpty()) {
                    item(key = "albums_header") {
                        Text(
                            text = "Álbumes",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 12.dp),
                        )
                    }
                    item(key = "albums_row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(albumResults, key = { it.key }) { album ->
                                AlbumCard(album = album, onClick = { onOpenAlbum(album) }, width = 140.dp)
                            }
                        }
                    }
                }
                if (trackResults.isNotEmpty()) {
                    item(key = "tracks_header") {
                        Text(
                            text = "Pistas",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 6.dp),
                        )
                    }
                    itemsIndexed(trackResults, key = { _, track -> track.id }) { index, track ->
                        TrackRow(
                            track = track,
                            onClick = { onPlayTracks(trackResults, index) },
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
    }
}

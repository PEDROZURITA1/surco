package com.pedro.surco.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.data.Track
import com.pedro.surco.data.formatBytes
import com.pedro.surco.data.formatDuration
import com.pedro.surco.data.formatTotalDuration
import com.pedro.surco.ui.components.CoverArt
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.SectionHeader
import com.pedro.surco.ui.components.SurcoRow
import com.pedro.surco.ui.components.SurcoTopBar
import com.pedro.surco.ui.components.TrackRow
import com.pedro.surco.ui.components.artFor
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.CopperBright
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class ArtistPlays(val name: String, val plays: Int, val tracks: Int, val artPath: String?)

@Composable
fun StatsScreen(
    library: LibraryUiState,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onTrackMore: (Track) -> Unit,
    onGoToLibrary: () -> Unit,
) {
    val byId = remember(library.tracks) { library.tracks.associateBy { it.id } }
    val totalPlays = remember(library.playCounts) { library.playCounts.values.sum() }
    val playedTracks = remember(library.playCounts) { library.playCounts.count { it.value > 0 } }
    val topTracks = remember(library.tracks, library.playCounts) {
        library.tracks.filter { (library.playCounts[it.id] ?: 0) > 0 }
            .sortedWith(compareByDescending<Track> { library.playCounts[it.id] ?: 0 }.thenBy { it.title.lowercase(Locale.ROOT) })
            .take(8)
    }
    val topArtists = remember(library.tracks, library.playCounts) {
        library.tracks.groupBy { it.artist }.map { (name, list) ->
            ArtistPlays(name, list.sumOf { library.playCounts[it.id] ?: 0 }, list.size, list.firstNotNullOfOrNull { it.artPath })
        }.filter { it.plays > 0 }.sortedByDescending { it.plays }.take(6)
    }
    val favoritesTracks = remember(library.tracks, library.favorites) {
        library.favorites.mapNotNull { byId[it] }
    }
    val ratingsCount = remember(library.ratings) {
        IntArray(6).also { counts -> library.ratings.values.forEach { if (it in 1..5) counts[it]++ } }
    }
    val ratedTotal = (1..5).sumOf { ratingsCount[it] }
    val recentHistory = remember(library.history) {
        library.history.sortedByDescending { it.playedAtMs }.take(10)
    }
    val dateFormat = remember { SimpleDateFormat("d MMM, HH:mm", Locale("es", "ES")) }

    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(title = "Estadísticas", subtitle = "Tu biblioteca en números", onBack = onBack)
        LazyColumn(
            contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            if (library.isEmpty) {
                item {
                    Text(
                        text = "Todavía no hay pistas en la biblioteca. Cuando el escaneo termine verás aquí tus datos de escucha.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                    )
                }
                return@LazyColumn
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile("Pistas", library.tracks.size.toString(), Modifier.weight(1f))
                    StatTile("Álbumes", library.albums.size.toString(), Modifier.weight(1f))
                    StatTile("Artistas", library.artists.size.toString(), Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile("Tiempo total", formatTotalDuration(library.totalDurationMs), Modifier.weight(1f))
                    StatTile("Alta resolución", "${library.hiResCount}", Modifier.weight(1f))
                    StatTile("Tamaño", formatBytes(library.tracks.sumOf { it.sizeBytes }), Modifier.weight(1f))
                }
            }

            item {
                Spacer(Modifier.height(20.dp))
                Overline("Escuchas", modifier = Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Surface1)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    StatLine("Reproducciones registradas", totalPlays.toString())
                    StatLine("Pistas escuchadas al menos una vez", "$playedTracks de ${library.tracks.size}")
                    StatLine("Pistas sin estrenar", (library.tracks.size - playedTracks).toString())
                    StatLine("Favoritas", favoritesTracks.size.toString())
                    StatLine("Tiempo de escucha estimado", formatTotalDuration(library.tracks.sumOf { t -> (library.playCounts[t.id] ?: 0) * t.durationMs }))
                    StatLine("Calificadas", if (ratedTotal == 0) "Ninguna" else "$ratedTotal (media ${String.format(Locale.US, "%.1f", (1..5).sumOf { it * ratingsCount[it] }.toDouble() / ratedTotal)} de 5)")
                    val lastScan = library.lastScanMs
                    if (lastScan > 0L) StatLine("Último escaneo", dateFormat.format(Date(lastScan)))
                }
            }

            if (ratedTotal > 0) {
                item {
                    Spacer(Modifier.height(18.dp))
                    Overline("Calificaciones", modifier = Modifier.padding(horizontal = 20.dp))
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Surface1)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        for (star in 5 downTo 1) {
                            val count = ratingsCount[star]
                            val fraction = if (ratedTotal > 0) count.toFloat() / ratedTotal else 0f
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                                Text("$star ★", style = MaterialTheme.typography.labelMedium, color = Copper, modifier = Modifier.width(34.dp))
                                Box(
                                    modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Surface2),
                                ) {
                                    if (count > 0) {
                                        Box(Modifier.fillMaxWidth(fraction.coerceAtLeast(0.03f)).height(8.dp).background(Copper))
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.width(28.dp))
                            }
                        }
                    }
                }
            }

            if (topArtists.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(18.dp))
                    SectionHeader("Artistas más escuchados")
                    Spacer(Modifier.height(4.dp))
                }
                items(topArtists, key = { "artist-${it.name}" }) { artist ->
                    val maxPlays = topArtists.first().plays.coerceAtLeast(1)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenArtist(artist.name) }
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArt(artist.artPath, 46.dp, corner = 23.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(artist.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${artist.plays} ${if (artist.plays == 1) "vez" else "veces"}", style = MaterialTheme.typography.labelMedium, color = Copper)
                            }
                            Spacer(Modifier.height(5.dp))
                            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Surface2)) {
                                Box(Modifier.fillMaxWidth((artist.plays.toFloat() / maxPlays).coerceIn(0.04f, 1f)).height(5.dp).background(Copper))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("${artist.tracks} ${if (artist.tracks == 1) "pista" else "pistas"} en la biblioteca", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }

            if (topTracks.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(16.dp))
                    SectionHeader("Pistas más escuchadas")
                    Spacer(Modifier.height(4.dp))
                }
                items(topTracks, key = { "top-${it.id}" }) { track ->
                    TrackRow(
                        track = track,
                        onClick = { onPlayTracks(topTracks, topTracks.indexOf(track)) },
                        onMore = { onTrackMore(track) },
                        artPath = library.artFor(track),
                        subtitleOverride = "${track.artist} · ${library.playCountOf(track.id)} ${if (library.playCountOf(track.id) == 1) "reproducción" else "reproducciones"}",
                    )
                }
            }

            if (recentHistory.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(16.dp))
                    SectionHeader("Últimas reproducciones")
                    Spacer(Modifier.height(4.dp))
                }
                items(recentHistory, key = { "hist-${it.trackId}-${it.playedAtMs}" }) { entry ->
                    val track = byId[entry.trackId] ?: return@items
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayTracks(listOf(track), 0) }
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArt(library.artFor(track), 42.dp, corner = 11.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(dateFormat.format(Date(entry.playedAtMs)), style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    }
                }
            }

            if (favoritesTracks.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(16.dp))
                    SectionHeader("Favoritas")
                    Spacer(Modifier.height(4.dp))
                }
                items(favoritesTracks.take(6), key = { "fav-${it.id}" }) { track ->
                    TrackRow(
                        track = track,
                        onClick = { onPlayTracks(favoritesTracks, favoritesTracks.indexOf(track)) },
                        onMore = { onTrackMore(track) },
                        artPath = library.artFor(track),
                        favorite = true,
                        rating = library.ratingOf(track.id),
                    )
                }
            }

            if (totalPlays == 0) {
                item {
                    Spacer(Modifier.height(12.dp))
                    SurcoRow(
                        icon = Icons.Rounded.LibraryMusic,
                        title = "Aún no hay reproducciones",
                        subtitle = "Escucha algunas pistas y vuelve para ver tus artistas y pistas más escuchadas.",
                        onClick = onGoToLibrary,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Surface1)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = CopperBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
    }
}

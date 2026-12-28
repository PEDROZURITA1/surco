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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.FAVORITES_PLAYLIST_ID
import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.data.Mix
import com.pedro.surco.data.SavedQueue
import com.pedro.surco.data.SmartContext
import com.pedro.surco.data.SmartPlaylist
import com.pedro.surco.data.SmartPlaylists
import com.pedro.surco.data.formatTotalDuration
import com.pedro.surco.ui.components.CoverArt
import com.pedro.surco.ui.components.EmptyState
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.SurcoChip
import com.pedro.surco.ui.components.SurcoIconButton
import com.pedro.surco.ui.components.artFor
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.CopperBright
import com.pedro.surco.ui.theme.Danger
import com.pedro.surco.ui.theme.OnCopper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary

@Composable
fun PlaylistsScreen(
    library: LibraryUiState,
    onCreatePlaylist: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenSmart: (String) -> Unit,
    onCreateSmart: () -> Unit,
    onOpenMix: (String) -> Unit,
    onLoadQueue: (SavedQueue) -> Unit,
    onDeleteQueue: (SavedQueue) -> Unit,
    onImportM3u: () -> Unit,
) {
    val byId = remember(library.tracks) { library.tracks.associateBy { it.id } }
    val favoriteTracks = remember(library.favorites, library.tracks) {
        library.favorites.mapNotNull { byId[it] }
    }
    val favoriteDuration = remember(favoriteTracks) { favoriteTracks.sumOf { it.durationMs } }
    // Solo cuentan las pistas presentes en la biblioteca actual: si la carpeta de música está
    // limitada, las listas conservan sus IDs pero muestran el recuento real.
    val playlistStats = remember(library.playlists, library.tracks) {
        library.playlists.associate { p ->
            val present = p.trackIds.mapNotNull { byId[it] }
            p.id to (present.size to present.sumOf { it.durationMs })
        }
    }
    val smartContext = remember(library.favorites, library.ratings, library.playCounts, library.lastPlayedMs) {
        SmartContext(library.favorites.toSet(), library.ratings, library.playCounts, library.lastPlayedMs)
    }
    val smartCounts = remember(library.smartPlaylists, library.tracks, smartContext) {
        library.smartPlaylists.associate { smart -> smart.id to SmartPlaylists.evaluate(library.tracks, smart, smartContext).size }
    }
    val mixes = remember(library.mixes) { library.mixes.filter { it.trackIds.isNotEmpty() } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Listas", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${library.playlists.size} ${if (library.playlists.size == 1) "lista propia" else "listas propias"} · ${library.smartPlaylists.size} ${if (library.smartPlaylists.size == 1) "inteligente" else "inteligentes"} · ${library.savedQueues.size} ${if (library.savedQueues.size == 1) "cola" else "colas"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                SurcoIconButton(Icons.Rounded.FileOpen, "Importar lista M3U", onImportM3u, tint = TextSecondary)
                SurcoIconButton(Icons.Rounded.Add, "Nueva lista", onCreatePlaylist)
            }
        }

        item(key = "favorites") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Copper.copy(alpha = 0.30f), Surface1, Surface1)))
                    .border(1.dp, Copper.copy(alpha = 0.25f), RoundedCornerShape(24.dp))
                    .clickable { onOpenPlaylist(FAVORITES_PLAYLIST_ID) }
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .background(Copper),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = OnCopper, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Overline("Colección especial")
                    Spacer(Modifier.height(4.dp))
                    Text("Favoritos", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (favoriteTracks.isEmpty()) "Marca pistas con el corazón" else "${favoriteTracks.size} ${if (favoriteTracks.size == 1) "pista" else "pistas"} · ${formatTotalDuration(favoriteDuration)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = CopperBright, modifier = Modifier.size(24.dp))
            }
        }

        if (mixes.isNotEmpty()) {
            item(key = "mixes_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Mezclas automáticas", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                        Spacer(Modifier.height(2.dp))
                        Text("Se recalculan solas con lo que escuchas y lo que añades", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
            item(key = "mixes_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(mixes, key = { "mix-${it.id}" }) { mix ->
                        MixTile(
                            mix = mix,
                            artPath = mix.trackIds.firstNotNullOfOrNull { id -> byId[id]?.let { library.artFor(it) } },
                            onClick = { onOpenMix(mix.id) },
                        )
                    }
                }
            }
        }

        item(key = "playlists_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 26.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Mis listas",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Nueva",
                    style = MaterialTheme.typography.labelLarge,
                    color = Copper,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onCreatePlaylist)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        if (library.playlists.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = "Crea tu primera lista",
                    message = "Agrupa pistas por estado de ánimo, época o lo que quieras escuchar después. Las listas se guardan solo en este teléfono.",
                    actionText = "Nueva lista",
                    onAction = onCreatePlaylist,
                )
            }
        } else {
            items(library.playlists, key = { it.id }) { playlist ->
                val count = playlistStats[playlist.id]?.first ?: 0
                val duration = playlistStats[playlist.id]?.second ?: 0L
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPlaylist(playlist.id) }
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(Surface1)
                            .border(1.dp, Outline.copy(alpha = 0.7f), RoundedCornerShape(17.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = Copper, modifier = Modifier.size(25.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = if (count == 0) "Vacía · añade pistas desde el menú de cada canción" else "$count ${if (count == 1) "pista" else "pistas"} · ${formatTotalDuration(duration)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted, modifier = Modifier.size(22.dp))
                }
            }
        }

        item(key = "smart_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 28.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Listas inteligentes", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Filtros por género, año, calificación, reproducciones, favoritos…",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Spacer(Modifier.width(8.dp))
                SurcoChip(text = "Nueva", selected = false, onClick = onCreateSmart)
            }
        }

        if (library.smartPlaylists.isEmpty()) {
            item(key = "smart_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Surface1)
                        .border(1.dp, Outline.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                        .padding(16.dp),
                ) {
                    Text(
                        text = "Crea una lista que se actualiza sola. Por ejemplo: «Género contiene Jazz y Calificación es al menos 4» o «Sin reproducir y Formato es FLAC».",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        } else {
            items(library.smartPlaylists, key = { "smart-${it.id}" }) { smart ->
                SmartRow(
                    smart = smart,
                    count = smartCounts[smart.id] ?: 0,
                    onClick = { onOpenSmart(smart.id) },
                )
            }
        }

        if (library.savedQueues.isNotEmpty()) {
            item(key = "queues_header") {
                Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 8.dp)) {
                    Text("Colas guardadas", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Lo que estabas escuchando, con su posición, orden y repetición",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            items(library.savedQueues, key = { "queue-${it.id}" }) { saved ->
                SavedQueueRow(
                    saved = saved,
                    present = saved.trackIds.count { it in byId },
                    onLoad = { onLoadQueue(saved) },
                    onDelete = { onDeleteQueue(saved) },
                )
            }
        }

        item(key = "footer") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 24.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Surface1)
                    .padding(16.dp),
            ) {
                Text(
                    text = "¿Tienes una lista en M3U? Impórtala y Surco buscará las pistas en tu biblioteca. También puedes exportar cualquier lista propia o los favoritos desde su pantalla.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Copper.copy(alpha = 0.14f))
                        .clickable(onClick = onImportM3u)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = Copper, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Importar archivo M3U", style = MaterialTheme.typography.labelLarge, color = CopperBright)
                }
            }
        }
    }
}

@Composable
private fun MixTile(
    mix: Mix,
    artPath: String?,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(236.dp)
            .height(118.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Surface2, Surface1, Surface1)))
            .border(1.dp, Outline.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
    ) {
        if (artPath != null) {
            CoverArt(artPath, 118.dp, corner = 22.dp)
        } else {
            Box(
                modifier = Modifier
                    .size(118.dp)
                    .background(Copper.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Copper, modifier = Modifier.size(30.dp))
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 108.dp, end = 12.dp),
        ) {
            Text(mix.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text("${mix.trackIds.size} ${if (mix.trackIds.size == 1) "pista" else "pistas"}", style = MaterialTheme.typography.labelMedium, color = Copper)
            Spacer(Modifier.height(2.dp))
            Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SmartRow(
    smart: SmartPlaylist,
    count: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(Copper.copy(alpha = 0.13f))
                .border(1.dp, Copper.copy(alpha = 0.35f), RoundedCornerShape(17.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Copper, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(smart.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(
                text = "$count ${if (count == 1) "pista" else "pistas"} · ${smart.rules.size} ${if (smart.rules.size == 1) "regla" else "reglas"}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val summary = remember(smart) { SmartPlaylists.describe(smart) }
            if (summary.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(summary, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun SavedQueueRow(
    saved: SavedQueue,
    present: Int,
    onLoad: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Surface1)
            .border(1.dp, Outline.copy(alpha = 0.5f), RoundedCornerShape(20.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onLoad)
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Surface2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = Copper, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(saved.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                val parts = buildList {
                    add("$present ${if (present == 1) "pista" else "pistas"}")
                    if (saved.shuffle) add("aleatorio")
                    when (saved.repeatMode) {
                        1 -> add("repetir todo")
                        2 -> add("repetir una")
                    }
                    if (saved.savedAt > 0L) add(java.text.SimpleDateFormat("d MMM", java.util.Locale("es", "ES")).format(java.util.Date(saved.savedAt)))
                }
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Copper)
                .clickable(onClick = onLoad),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Cargar cola", tint = OnCopper, modifier = Modifier.size(21.dp))
        }
        SurcoIconButton(
            icon = Icons.Rounded.Close,
            contentDescription = "Eliminar cola guardada",
            onClick = onDelete,
            tint = Danger.copy(alpha = 0.85f),
            size = 38.dp,
            iconSize = 18.dp,
        )
    }
}

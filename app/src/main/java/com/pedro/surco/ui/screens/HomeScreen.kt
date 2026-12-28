package com.pedro.surco.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedro.surco.data.Album
import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.data.Mix
import com.pedro.surco.data.Track
import com.pedro.surco.playback.PlayerUiState
import com.pedro.surco.ui.components.AlbumCard
import com.pedro.surco.ui.components.CoverArt
import com.pedro.surco.ui.components.EmptyState
import com.pedro.surco.ui.components.HiResChip
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.SectionHeader
import com.pedro.surco.ui.components.artFor
import com.pedro.surco.ui.components.rememberArt
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.CopperBright
import com.pedro.surco.ui.theme.OnCopper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.SpaceGrotesk
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary
import java.time.LocalTime

@Composable
fun HomeScreen(
    library: LibraryUiState,
    player: PlayerUiState,
    hasStorage: Boolean,
    onToggleCurrent: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenLibraryTracks: () -> Unit,
    onOpenLibraryAlbums: () -> Unit,
    onRescan: () -> Unit,
    onRequestStorage: () -> Unit,
    onOpenMix: (Mix) -> Unit,
    onOpenStats: () -> Unit,
    onOpenScrobble: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenBatchTag: () -> Unit,
) {
    val greeting = remember {
        when (LocalTime.now().hour) {
            in 0..11 -> "Buenos días"
            in 12..18 -> "Buenas tardes"
            else -> "Buenas noches"
        }
    }
    val recentTracks = remember(library.tracks, library.recentIds) {
        library.recentIds.mapNotNull { id -> library.tracks.firstOrNull { it.id == id } }.take(12)
    }
    val currentTrack = remember(library.tracks, player.trackId) {
        player.trackId?.let { id -> library.tracks.firstOrNull { it.id == id } }
    }
    val heroTrack = currentTrack
        ?: recentTracks.firstOrNull()
        ?: library.tracks.firstOrNull { it.isHiRes }
        ?: library.tracks.firstOrNull()
    val heroAlbum = remember(heroTrack, library.albums) {
        heroTrack?.let { t -> library.albums.firstOrNull { album -> album.tracks.any { it.id == t.id } } }
    }
    val heroArt = heroAlbum?.artPath ?: heroTrack?.artPath
    val byId = remember(library.tracks) { library.tracks.associateBy { it.id } }
    val mixes = remember(library.mixes) { library.mixes.filter { it.id != "favorites" && it.trackIds.isNotEmpty() } }
    val heroLabel = when {
        currentTrack != null -> if (player.isPlaying) "SONANDO AHORA" else "CONTINÚA ESCUCHANDO"
        recentTracks.isNotEmpty() -> "LO ÚLTIMO QUE SONÓ"
        heroTrack?.isHiRes == true -> "DESTACADO EN ALTA RESOLUCIÓN"
        else -> "PARA EMPEZAR"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 20.dp),
    ) {
        item(key = "header") {
            Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Overline("Tu música local")
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "Surco",
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 34.sp,
                                    letterSpacing = (-1.2).sp,
                                ),
                                color = TextPrimary,
                            )
                            Box(
                                Modifier
                                    .padding(start = 5.dp, bottom = 6.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Copper),
                            )
                        }
                    }
                    if (library.scanning) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(color = Copper, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Analizando…", style = MaterialTheme.typography.labelMedium, color = Copper)
                        }
                    } else {
                        Text(greeting, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        when {
            !hasStorage -> item(key = "no_permission") {
                EmptyState(
                    icon = Icons.Rounded.FolderOpen,
                    title = "Concede acceso a tu música",
                    message = "Surco necesita permiso de archivos para encontrar tus pistas y escanear la biblioteca.",
                    actionText = "Conceder acceso",
                    onAction = onRequestStorage,
                )
            }
            library.isEmpty && library.scanning -> item(key = "scanning_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Surface1)
                        .border(1.dp, Outline, RoundedCornerShape(24.dp))
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = Copper, strokeWidth = 2.5.dp, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("Analizando tu música…", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    val progressText = if (library.scanTotal > 0) "${library.scanDone} de ${library.scanTotal} archivos" else "Buscando archivos de audio"
                    Text(progressText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    if (library.scanTotal > 0) {
                        Spacer(Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { library.scanDone.toFloat() / library.scanTotal.coerceAtLeast(1) },
                            color = Copper,
                            trackColor = Surface2,
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        )
                    }
                }
            }
            library.isEmpty -> item(key = "empty") {
                EmptyState(
                    icon = Icons.Rounded.LibraryMusic,
                    title = "Tu biblioteca está vacía",
                    message = "No se encontraron archivos de audio compatibles. Copia tu música al teléfono o descarga un archivo por URL.",
                    actionText = "Escanear de nuevo",
                    onAction = onRescan,
                    secondaryText = "Descargar por URL",
                    onSecondary = onOpenDownloads,
                )
            }
            heroTrack != null -> item(key = "hero") {
                HeroCard(
                    track = heroTrack,
                    artPath = heroArt,
                    label = heroLabel,
                    isPlaying = currentTrack?.id == heroTrack.id && player.isPlaying,
                    onClick = if (currentTrack != null) onOpenPlayer else null,
                    onPlay = {
                        if (currentTrack?.id == heroTrack.id && player.queueSize > 0) {
                            onToggleCurrent()
                        } else if (heroAlbum != null) {
                            val index = heroAlbum.tracks.indexOfFirst { it.id == heroTrack.id }.coerceAtLeast(0)
                            onPlayTracks(heroAlbum.tracks, index)
                        } else {
                            onPlayTracks(listOf(heroTrack), 0)
                        }
                    },
                )
            }
        }

        if (library.scanning && !library.isEmpty) {
            item(key = "scan_strip") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Surface1)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(color = Copper, strokeWidth = 2.dp, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(10.dp))
                    val label = if (library.scanTotal > 0) "Actualizando biblioteca · ${library.scanDone}/${library.scanTotal}" else "Actualizando biblioteca…"
                    Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                }
            }
        }

        if (!library.isEmpty) {
            item(key = "stats") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max)
                        .padding(horizontal = 20.dp)
                        .padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile(value = library.tracks.size.toString(), label = if (library.tracks.size == 1) "pista" else "pistas", modifier = Modifier.weight(1f).fillMaxHeight())
                    StatTile(value = library.albums.size.toString(), label = if (library.albums.size == 1) "álbum" else "álbumes", modifier = Modifier.weight(1f).fillMaxHeight())
                    StatTile(value = library.hiResCount.toString(), label = "en alta resolución", modifier = Modifier.weight(1f).fillMaxHeight())
                }
            }
        }

        if (mixes.isNotEmpty()) {
            item(key = "mixes_header") {
                SectionHeader(
                    title = "Mezclas para ti",
                    modifier = Modifier.padding(top = 24.dp, bottom = 12.dp),
                )
            }
            item(key = "mixes_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(mixes, key = { "mix-${it.id}" }) { mix ->
                        val artPath = mix.trackIds.firstNotNullOfOrNull { id -> byId[id]?.let { library.artFor(it) } }
                        MixCard(mix = mix, artPath = artPath, onClick = { onOpenMix(mix) })
                    }
                }
            }
        }

        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickAction(
                    icon = Icons.Rounded.Tune,
                    label = "Ecualizador",
                    onClick = onOpenEqualizer,
                    modifier = Modifier.weight(1f),
                )
                QuickAction(
                    icon = Icons.Rounded.Download,
                    label = "Descargar",
                    onClick = onOpenDownloads,
                    modifier = Modifier.weight(1f),
                )
                QuickAction(
                    icon = Icons.Rounded.Refresh,
                    label = if (library.scanning) "Analizando" else "Escanear",
                    onClick = { if (!library.scanning) onRescan() },
                    modifier = Modifier.weight(1f),
                    busy = library.scanning,
                )
                QuickAction(
                    icon = Icons.Rounded.Headphones,
                    label = "Salida",
                    onClick = onOpenAudioOutput,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickAction(
                    icon = Icons.Rounded.BarChart,
                    label = "Estadísticas",
                    onClick = onOpenStats,
                    modifier = Modifier.weight(1f),
                )
                QuickAction(
                    icon = Icons.Rounded.CloudUpload,
                    label = "Scrobbling",
                    onClick = onOpenScrobble,
                    modifier = Modifier.weight(1f),
                )
                QuickAction(
                    icon = Icons.Rounded.Backup,
                    label = "Copia",
                    onClick = onOpenBackup,
                    modifier = Modifier.weight(1f),
                )
                QuickAction(
                    icon = Icons.Rounded.EditNote,
                    label = "Etiquetas",
                    onClick = onOpenBatchTag,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (recentTracks.isNotEmpty()) {
            item(key = "recent_header") {
                SectionHeader(
                    title = "Recientes",
                    modifier = Modifier.padding(top = 20.dp, bottom = 12.dp),
                    actionText = "Ver todo",
                    onAction = onOpenLibraryTracks,
                )
            }
            item(key = "recent_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(recentTracks, key = { _, track -> track.id }) { index, track ->
                        RecentCard(
                            track = track,
                            artPath = library.artFor(track),
                            isCurrent = player.trackId == track.id,
                            onClick = { onPlayTracks(recentTracks, index) },
                        )
                    }
                }
            }
        }

        if (library.albums.isNotEmpty()) {
            item(key = "albums_header") {
                SectionHeader(
                    title = "Álbumes",
                    modifier = Modifier.padding(top = 26.dp, bottom = 12.dp),
                    actionText = "Ver todo",
                    onAction = onOpenLibraryAlbums,
                )
            }
            item(key = "albums_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(library.albums.take(15), key = { it.key }) { album ->
                        AlbumCard(album = album, onClick = { onOpenAlbum(album) })
                    }
                }
            }
        }

        if (currentTrack != null && library.scanning) {
            item(key = "spacer_tail") { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun MixCard(
    mix: Mix,
    artPath: String?,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(232.dp)
            .height(112.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Surface2, Surface1, Surface1)))
            .border(1.dp, Outline.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
    ) {
        if (artPath != null) {
            CoverArt(artPath, 112.dp, corner = 22.dp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 0.dp))
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(84.dp)
                    .padding(start = 14.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Copper.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Copper, modifier = Modifier.size(26.dp))
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 102.dp, end = 12.dp),
        ) {
            Text(
                text = mix.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${mix.trackIds.size} ${if (mix.trackIds.size == 1) "pista" else "pistas"}",
                style = MaterialTheme.typography.labelMedium,
                color = Copper,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = mix.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HeroCard(
    track: Track,
    artPath: String?,
    label: String,
    isPlaying: Boolean,
    onClick: (() -> Unit)?,
    onPlay: () -> Unit,
) {
    val art = rememberArt(artPath ?: track.artPath, 600)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(226.dp)
            .clip(RoundedCornerShape(26.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = 0.9f,
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(Color(0xFF30241A), Surface2))),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x3308090B), Color(0xA608090B), Color(0xF508090B)),
                    )
                ),
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Overline(label, color = CopperBright)
            Spacer(Modifier.height(8.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.82f),
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = buildString {
                    append(track.artist)
                    if (track.album.isNotBlank() && track.album != "Sin álbum") {
                        append(" · ")
                        append(track.album)
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.72f),
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Copper))
                Spacer(Modifier.width(7.dp))
                Text(track.qualityLabel, style = MaterialTheme.typography.labelMedium, color = CopperBright)
                if (track.isHiRes) {
                    Spacer(Modifier.width(8.dp))
                    HiResChip()
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .size(56.dp)
                .clip(CircleShape)
                .background(Copper)
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                tint = OnCopper,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Surface1)
            .border(1.dp, Outline.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 13.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold),
            color = TextPrimary,
            maxLines = 1,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 2,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Surface1)
                .border(1.dp, Outline.copy(alpha = 0.7f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(color = Copper, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                Icon(icon, contentDescription = null, tint = Copper, modifier = Modifier.size(23.dp))
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary, maxLines = 1)
    }
}

@Composable
private fun RecentCard(track: Track, artPath: String?, isCurrent: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Box {
            CoverArt(artPath ?: track.artPath, 136.dp, corner = 18.dp)
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Copper),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = OnCopper, modifier = Modifier.size(16.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = if (isCurrent) Copper else TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
    }
}

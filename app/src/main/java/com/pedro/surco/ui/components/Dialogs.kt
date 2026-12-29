package com.pedro.surco.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.Playlist
import com.pedro.surco.data.Track
import com.pedro.surco.data.formatBytes
import com.pedro.surco.data.formatDuration
import com.pedro.surco.data.formatSampleRate
import com.pedro.surco.playback.SleepTimerMode
import com.pedro.surco.playback.SleepTimerState
import com.pedro.surco.ui.PlaylistDialogMode
import com.pedro.surco.ui.PlaylistDialogState
import com.pedro.surco.ui.TrackMenuRequest
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.CopperBright
import com.pedro.surco.ui.theme.Danger
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.Surface3
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurcoSheet(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = Surface1,
        contentColor = TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Surface3) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
        ) {
            content()
        }
    }
}

@Composable
fun SheetTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        color = TextPrimary,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 2.dp, bottom = 10.dp),
    )
}

@Composable
fun SheetAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = Copper,
    labelColor: Color = TextPrimary,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = labelColor, modifier = Modifier.weight(1f))
        if (trailing != null) trailing()
    }
}

@Composable
fun TrackMenuSheet(
    request: TrackMenuRequest,
    isFavorite: Boolean,
    rating: Int,
    artPath: String?,
    onDismiss: () -> Unit,
    onPlayNow: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSetRating: (Int) -> Unit,
    onEditTags: () -> Unit,
    onEditLyrics: () -> Unit,
    onShowInfo: () -> Unit,
    onRemoveFromPlaylist: () -> Unit,
) {
    val track = request.track
    SurcoSheet(onDismiss = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArt(artPath ?: track.artPath, 54.dp, corner = 13.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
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
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 22.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (rating > 0) "Calificación $rating de 5" else "Sin calificar",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.weight(1f).padding(start = 6.dp),
            )
            RatingStars(rating = rating, onRate = onSetRating, size = 24.dp)
        }
        Spacer(Modifier.height(4.dp))
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 470.dp).verticalScroll(rememberScrollState()),
        ) {
            SheetAction(Icons.Rounded.PlayArrow, "Reproducir ahora", onPlayNow)
            SheetAction(Icons.Rounded.QueuePlayNext, "Reproducir a continuación", onPlayNext)
            SheetAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "Añadir a la cola", onAddToQueue)
            SheetAction(Icons.AutoMirrored.Rounded.QueueMusic, "Añadir a una lista", onAddToPlaylist)
            SheetAction(
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                onClick = onToggleFavorite,
                tint = if (isFavorite) CopperBright else Copper,
            )
            if (!track.isCueTrack) {
                SheetAction(Icons.Rounded.Lyrics, "Editar letra (LRC)", onEditLyrics)
            }
            if (track.canEditTags) {
                SheetAction(Icons.Rounded.Edit, "Editar etiquetas", onEditTags)
            }
            SheetAction(Icons.Rounded.Info, "Información técnica", onShowInfo)
            if (request.fromPlaylistId != null) {
                SheetAction(
                    Icons.Rounded.RemoveCircleOutline,
                    "Quitar de esta lista",
                    onRemoveFromPlaylist,
                    tint = Danger,
                    labelColor = Danger,
                )
            }
        }
    }
}

@Composable
fun AddToPlaylistSheet(
    track: Track,
    playlists: List<Playlist>,
    presentTrackIds: Set<String>,
    onSelect: (Playlist) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    SurcoSheet(onDismiss = onDismiss) {
        SheetTitle("Añadir a una lista")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            SheetAction(Icons.Rounded.Add, "Nueva lista", onCreateNew)
            if (playlists.isEmpty()) {
                Text(
                    text = "Todavía no tienes listas. Crea una para guardar esta pista.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                )
            }
            playlists.forEach { playlist ->
                val contains = track.id in playlist.trackIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !contains) { onSelect(playlist) }
                        .padding(horizontal = 22.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Surface2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = Copper, modifier = Modifier.size(21.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (contains) TextMuted else TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val count = playlist.trackIds.count { it in presentTrackIds }
                        Text(
                            text = if (contains) "Ya está en esta lista" else "$count ${if (count == 1) "pista" else "pistas"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NameDialog(
    title: String,
    hint: String,
    initial: String,
    placeholder: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial) }
    val canSave = name.trim().isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface1,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        shape = RoundedCornerShape(26.dp),
        title = { Text(text = title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column {
                Text(text = hint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    singleLine = true,
                    placeholder = { Text(placeholder, color = TextMuted) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canSave) onConfirm(name) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Copper,
                        unfocusedBorderColor = Outline,
                        cursorColor = Copper,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = Surface2,
                        unfocusedContainerColor = Surface2,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (canSave) onConfirm(name) }, enabled = canSave) {
                Text(confirmLabel, color = if (canSave) Copper else TextMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = TextSecondary) }
        },
    )
}

@Composable
fun PlaylistNameDialog(
    state: PlaylistDialogState,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val isRename = state.mode == PlaylistDialogMode.RENAME
    NameDialog(
        title = if (isRename) "Renombrar lista" else "Nueva lista",
        hint = if (state.addTrackId != null) "La lista se creará con la pista seleccionada." else "Ponle un nombre a la lista.",
        initial = state.playlist?.name.orEmpty(),
        placeholder = "Nombre de la lista",
        confirmLabel = if (isRename) "Guardar" else "Crear",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
fun SaveQueueDialog(
    suggestedName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    NameDialog(
        title = "Guardar la cola actual",
        hint = "Se guardan las pistas, la posición, el orden aleatorio y la repetición. Podrás recuperarla desde Listas.",
        initial = suggestedName,
        placeholder = "Nombre de la cola",
        confirmLabel = "Guardar",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
private fun InfoRow(label: String, value: String, valueColor: Color = TextPrimary) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.width(118.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun TrackInfoSheet(
    track: Track,
    artPath: String?,
    rating: Int,
    playCount: Int,
    lastPlayedMs: Long?,
    onDismiss: () -> Unit,
) {
    SurcoSheet(onDismiss = onDismiss) {
        SheetTitle("Información técnica")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverArt(artPath ?: track.artPath, 64.dp, corner = 15.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleLarge, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    Text(track.artist, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (rating > 0 || playCount > 0) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = buildList {
                                if (rating > 0) add("$rating/5 estrellas")
                                if (playCount > 0) add("$playCount ${if (playCount == 1) "reproducción" else "reproducciones"}")
                            }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = Copper,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Column {
                    InfoRow("Formato", track.format, CopperBright)
                    track.bitsPerSample?.let { InfoRow("Profundidad", "$it bits") }
                    track.sampleRateHz?.let { InfoRow("Frecuencia", formatSampleRate(it)) }
                    track.channels?.let { InfoRow("Canales", if (it == 2) "2 (estéreo)" else if (it == 1) "1 (mono)" else "$it") }
                    track.bitrateKbps?.let { InfoRow("Tasa de bits", "$it kbps") }
                    InfoRow("Duración", formatDuration(track.durationMs))
                    InfoRow("Tamaño", formatBytes(track.sizeBytes))
                    if (track.isCueTrack) {
                        val start = track.clipStartMs ?: 0L
                        val end = track.clipEndMs
                        InfoRow("Hoja CUE", if (end != null) "${formatDuration(start)} – ${formatDuration(end)}" else "Desde ${formatDuration(start)}", CopperBright)
                    }
                    track.replayGainTrackDb?.let { InfoRow("ReplayGain pista", String.format(Locale.US, "%+.2f dB", it)) }
                    track.replayGainAlbumDb?.let { InfoRow("ReplayGain álbum", String.format(Locale.US, "%+.2f dB", it)) }
                    track.replayGainTrackPeak?.let { InfoRow("Pico pista", String.format(Locale.US, "%.4f", it)) }
                    track.replayGainAlbumPeak?.let { InfoRow("Pico álbum", String.format(Locale.US, "%.4f", it)) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Column {
                    track.year?.let { InfoRow("Año", it.toString()) }
                    track.genre?.takeIf { it.isNotBlank() }?.let { InfoRow("Género", it) }
                    track.composer?.takeIf { it.isNotBlank() }?.let { InfoRow("Compositor", it) }
                    track.albumArtist.takeIf { it.isNotBlank() }?.let { InfoRow("Artista de álbum", it) }
                    val tn = track.trackNumber
                    if (tn != null) {
                        val total = track.totalTracks
                        InfoRow("Pista", if (total != null) "$tn de $total" else tn.toString())
                    }
                    track.discNumber?.let { InfoRow("Disco", it.toString()) }
                    if (track.hasLyrics) InfoRow("Letras", if (track.embeddedLyrics.isNullOrBlank()) "Archivo .lrc" else "Incrustadas", CopperBright)
                    track.comment?.takeIf { it.isNotBlank() }?.let { InfoRow("Comentario", it) }
                    lastPlayedMs?.let {
                        InfoRow("Última escucha", SimpleDateFormat("d MMM yyyy, HH:mm", Locale("es", "ES")).format(Date(it)))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            InfoRow("Archivo", track.path)
            InfoRow("Carpeta", track.folderPath)
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
fun SleepTimerSheet(
    state: SleepTimerState,
    minutesLeft: Int,
    onMinutes: (Int) -> Unit,
    onEndOfTrack: () -> Unit,
    onEndOfAlbum: () -> Unit,
    onTracks: (Int) -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    SurcoSheet(onDismiss = onDismiss) {
        SheetTitle("Temporizador de apagado")
        Text(
            text = when {
                !state.active -> "Elige cuándo quieres que se detenga la reproducción."
                state.mode == SleepTimerMode.MINUTES -> "La música se pausará en $minutesLeft ${if (minutesLeft == 1) "minuto" else "minutos"}."
                state.mode == SleepTimerMode.END_OF_TRACK -> "La música se pausará cuando termine la pista actual."
                state.mode == SleepTimerMode.END_OF_ALBUM -> "La música se pausará al terminar este álbum."
                state.mode == SleepTimerMode.TRACKS -> "La música se pausará tras ${state.tracks} ${if (state.tracks == 1) "pista" else "pistas"} más."
                else -> state.label
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 22.dp),
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(15, 30, 45, 60).forEach { minutes ->
                SurcoChip(
                    text = "$minutes min",
                    selected = state.active && state.mode == SleepTimerMode.MINUTES && minutesLeft == minutes,
                    onClick = { onMinutes(minutes) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SurcoChip(text = "90 min", selected = false, onClick = { onMinutes(90) }, modifier = Modifier.weight(1f))
            SurcoChip(text = "120 min", selected = false, onClick = { onMinutes(120) }, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        SheetAction(
            icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
            label = "Al final de la pista actual",
            onClick = onEndOfTrack,
            tint = if (state.active && state.mode == SleepTimerMode.END_OF_TRACK) CopperBright else Copper,
        )
        SheetAction(
            icon = Icons.Rounded.Album,
            label = "Al final del álbum actual",
            onClick = onEndOfAlbum,
            tint = if (state.active && state.mode == SleepTimerMode.END_OF_ALBUM) CopperBright else Copper,
        )
        Text(
            text = "En unas cuantas pistas",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 8.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(2, 5, 10).forEach { count ->
                SurcoChip(
                    text = "$count pistas",
                    selected = state.active && state.mode == SleepTimerMode.TRACKS && state.tracks == count,
                    onClick = { onTracks(count) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (state.active) {
            Spacer(Modifier.height(8.dp))
            SheetAction(
                icon = Icons.Rounded.Timer,
                label = "Desactivar temporizador",
                onClick = onCancelTimer,
                tint = Danger,
                labelColor = Danger,
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}

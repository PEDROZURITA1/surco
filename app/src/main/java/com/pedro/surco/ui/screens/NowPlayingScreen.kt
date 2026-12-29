package com.pedro.surco.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedro.surco.data.AppSettings
import com.pedro.surco.data.LyricLine
import com.pedro.surco.data.LyricsLoader
import com.pedro.surco.data.ParsedLyrics
import com.pedro.surco.data.Track
import com.pedro.surco.data.formatDuration
import com.pedro.surco.data.lyricHighlightSegments
import com.pedro.surco.playback.AbRepeatState
import com.pedro.surco.playback.AppliedReplayGain
import com.pedro.surco.playback.PlaybackConnection
import com.pedro.surco.playback.PlayerUiState
import com.pedro.surco.playback.QueueItem
import com.pedro.surco.playback.SleepTimerState
import com.pedro.surco.playback.SpectrumBus
import com.pedro.surco.playback.formatGainDb
import com.pedro.surco.ui.components.CoverArt
import com.pedro.surco.ui.components.EmptyState
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.PillStyle
import com.pedro.surco.ui.components.RatingStars
import com.pedro.surco.ui.components.SaveQueueDialog
import com.pedro.surco.ui.components.SheetAction
import com.pedro.surco.ui.components.SheetTitle
import com.pedro.surco.ui.components.SurcoIconButton
import com.pedro.surco.ui.components.SurcoSheet
import com.pedro.surco.ui.components.rememberArt
import com.pedro.surco.ui.theme.Bg
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.CopperBright
import com.pedro.surco.ui.theme.Danger
import com.pedro.surco.ui.theme.OnCopper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Sage
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.Surface3
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun NowPlayingScreen(
    player: PlayerUiState,
    track: Track?,
    artPath: String?,
    isFavorite: Boolean,
    rating: Int,
    timer: SleepTimerState,
    ab: AbRepeatState,
    playback: PlaybackConnection,
    settings: AppSettings,
    appliedReplayGain: AppliedReplayGain?,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSetRating: (Int) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onEditTags: (Track) -> Unit,
    onEditLyrics: (Track) -> Unit,
    onOpenEqualizer: () -> Unit,
    onShowInfo: (Track) -> Unit,
    onSaveQueue: (String) -> Boolean,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onResetTuning: () -> Unit,
    onSetLyricsOffset: (Int) -> Unit,
) {
    var showLyrics by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showTuning by remember { mutableStateOf(false) }
    var showSaveQueue by remember { mutableStateOf(false) }
    var showAb by remember { mutableStateOf(false) }
    val art = rememberArt(artPath ?: track?.artPath, 900)
    val tuningActive = abs(settings.speed - 1f) > 0.001f || abs(settings.pitchSemitones) > 0.01f

    Box(Modifier.fillMaxSize().background(Bg)) {
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.62f else 0.28f,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(64.dp) else Modifier),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Bg.copy(alpha = 0.62f),
                        0.42f to Bg.copy(alpha = 0.80f),
                        0.75f to Bg.copy(alpha = 0.96f),
                        1f to Bg,
                    )
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp),
        ) {
            // Barra superior
            Row(
                modifier = Modifier.fillMaxWidth().height(50.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SurcoIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Cerrar reproductor",
                    onClick = onBack,
                    size = 40.dp,
                    iconSize = 30.dp,
                )
                Column(
                    modifier = Modifier.weight(1f).padding(start = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Overline(if (player.isPlaying) "Reproduciendo" else "En pausa")
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = player.album.ifBlank { "Surco" },
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SurcoIconButton(
                    icon = Icons.Rounded.Timer,
                    contentDescription = "Temporizador",
                    onClick = onOpenSleepTimer,
                    tint = if (timer.active) Sage else TextSecondary,
                    size = 40.dp,
                    iconSize = 22.dp,
                )
                SurcoIconButton(
                    icon = Icons.Rounded.MoreVert,
                    contentDescription = "Más opciones",
                    onClick = { showMore = true },
                    tint = TextSecondary,
                    size = 40.dp,
                    iconSize = 22.dp,
                )
            }

            // Portada y visualizador
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val side = minOf(maxWidth, maxHeight).coerceAtMost(370.dp)
                    if (art != null) {
                        Image(
                            bitmap = art,
                            contentDescription = "Portada de ${track?.album.orEmpty()}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(side)
                                .shadow(26.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black)
                                .clip(RoundedCornerShape(28.dp)),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(side)
                                .shadow(26.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black)
                                .clip(RoundedCornerShape(28.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFF33261B), Surface2, Surface1)))
                                .border(1.dp, Outline, RoundedCornerShape(28.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Copper, modifier = Modifier.size(58.dp))
                                Spacer(Modifier.height(10.dp))
                                Overline(track?.format ?: "SURCO", color = CopperBright)
                            }
                        }
                    }
                }
                if (settings.visualizer) {
                    SpectrumStrip(
                        active = player.isPlaying,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                            .height(46.dp),
                    )
                }
            }

            // Información de la pista
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = player.title.ifBlank { "Sin título" },
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "titulo",
                    ) { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = player.artist.ifBlank { "Artista desconocido" },
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (track != null) {
                    SurcoIconButton(
                        icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                        onClick = onToggleFavorite,
                        tint = if (isFavorite) Copper else TextSecondary,
                        size = 46.dp,
                        iconSize = 27.dp,
                    )
                }
            }

            if (track != null) {
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Copper.copy(alpha = 0.15f))
                            .border(1.dp, Copper.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(track.compactQualityLabel, style = MaterialTheme.typography.labelSmall, color = CopperBright)
                    }
                    if (track.isHiRes) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Sage.copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text("HI-RES", style = MaterialTheme.typography.labelSmall, color = Sage)
                        }
                    }
                    if (tuningActive) {
                        Text(
                            text = buildString {
                                if (abs(settings.speed - 1f) > 0.001f) append(String.format(Locale.US, "%.2f×", settings.speed))
                                if (abs(settings.pitchSemitones) > 0.01f) {
                                    if (isNotEmpty()) append(" · ")
                                    append(String.format(Locale.US, "%+.0f st", settings.pitchSemitones))
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Copper,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Copper.copy(alpha = 0.1f))
                                .clickable { showTuning = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    if (LyricsLoader.hasAnyLyrics(track)) {
                        Text(
                            text = "Letras",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showLyrics = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                    if (ab.startMs != null || ab.endMs != null) {
                        Text(
                            text = "A–B activo",
                            style = MaterialTheme.typography.labelMedium,
                            color = Sage,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Sage.copy(alpha = 0.12f))
                                .clickable { showAb = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                appliedReplayGain?.let { rg ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "ReplayGain ${formatGainDb(rg.appliedGainDb)} · ${rg.source.lowercase(Locale("es", "ES"))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Progreso
            Spacer(Modifier.height(2.dp))
            SeekBar(player = player, onSeek = { playback.seekTo(it) })

            // Controles
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SurcoIconButton(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = if (player.shuffle) "Desactivar aleatorio" else "Activar aleatorio",
                    onClick = { playback.toggleShuffle() },
                    tint = if (player.shuffle) Copper else TextSecondary,
                    size = 44.dp,
                )
                SurcoIconButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Anterior",
                    onClick = { playback.previous() },
                    tint = TextPrimary,
                    size = 54.dp,
                    iconSize = 32.dp,
                )
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Copper)
                        .clickable { playback.togglePlayPause() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (player.isPlaying) "Pausar" else "Reproducir",
                        tint = OnCopper,
                        modifier = Modifier.size(40.dp),
                    )
                }
                SurcoIconButton(
                    icon = if (player.repeatMode == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = player.repeatLabel,
                    onClick = { playback.cycleRepeat() },
                    tint = if (player.repeatMode != 0) Copper else TextSecondary,
                    size = 44.dp,
                )
                SurcoIconButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Siguiente",
                    onClick = { playback.next() },
                    tint = if (player.hasNext) TextPrimary else TextMuted.copy(alpha = 0.4f),
                    enabled = player.hasNext,
                    size = 54.dp,
                    iconSize = 32.dp,
                )
            }

            // Acciones secundarias
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillButton(
                    text = "Letras",
                    onClick = { showLyrics = true },
                    icon = Icons.Rounded.Subtitles,
                    style = PillStyle.Tonal,
                    height = 42.dp,
                    modifier = Modifier.weight(1f),
                )
                PillButton(
                    text = if (player.queueSize > 1) "Cola · ${player.queueSize}" else "Cola",
                    onClick = { showQueue = true },
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    style = PillStyle.Tonal,
                    height = 42.dp,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (showAb || ab.startMs != null) Copper.copy(alpha = 0.2f) else Surface2)
                        .clickable { showAb = !showAb },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("A–B", style = MaterialTheme.typography.labelLarge, color = if (showAb || ab.startMs != null) CopperBright else TextSecondary)
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (tuningActive) Copper.copy(alpha = 0.2f) else Surface2)
                        .clickable { showTuning = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = "Velocidad y tono", tint = if (tuningActive) CopperBright else Copper, modifier = Modifier.size(21.dp))
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Surface2)
                        .clickable { onOpenEqualizer() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = "Ecualizador", tint = Copper, modifier = Modifier.size(21.dp))
                }
            }

            if (showAb) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Surface1.copy(alpha = 0.9f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AbButton(
                            label = if (ab.startMs != null) "Inicio ${formatDuration(ab.startMs)}" else "Marca A",
                            active = ab.startMs != null,
                            onClick = { playback.markAbStart() },
                            modifier = Modifier.weight(1f),
                        )
                        AbButton(
                            label = if (ab.endMs != null) "Fin ${formatDuration(ab.endMs)}" else "Marca B",
                            active = ab.endMs != null,
                            onClick = { playback.markAbEnd() },
                            modifier = Modifier.weight(1f),
                        )
                        AbButton(
                            label = "Quitar",
                            active = false,
                            onClick = { playback.clearAb() },
                            modifier = Modifier.weight(0.7f),
                            danger = ab.startMs != null || ab.endMs != null,
                        )
                    }
                    val message = when {
                        ab.message != null -> ab.message
                        ab.active -> "Repitiendo el tramo de ${formatDuration(ab.startMs ?: 0L)} a ${formatDuration(ab.endMs ?: 0L)}."
                        ab.startMs != null -> "Inicio marcado. Deja sonar la música y pulsa «Marca B» para cerrar el tramo."
                        else -> "Marca el inicio y el fin del tramo que quieras repetir."
                    }
                    if (!message.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(message, style = MaterialTheme.typography.bodySmall, color = if (ab.active) Sage else TextSecondary)
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }

    if (showLyrics && track != null) {
        LyricsSheet(
            track = track,
            positionMs = player.positionMs,
            offsetMs = settings.lyricsOffsetMs,
            onOffset = onSetLyricsOffset,
            onSeek = { playback.seekTo(it) },
            onEditLyrics = {
                showLyrics = false
                onEditLyrics(track)
            },
            onDismiss = { showLyrics = false },
        )
    }

    if (showQueue) {
        val queue = remember(player.timelineVersion, player.queueSize) { playback.queue() }
        QueueSheet(
            queue = queue,
            currentIndex = player.queueIndex,
            isPlaying = player.isPlaying,
            onPlay = { index -> playback.queuePlay(index) },
            onRemove = { index -> playback.queueRemove(index) },
            onClear = { playback.clearQueue() },
            onSaveQueue = { showSaveQueue = true },
            onDismiss = { showQueue = false },
        )
    }

    if (showMore) {
        SurcoSheet(onDismiss = { showMore = false }) {
            SheetTitle("Opciones")
            if (track != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Calificación", style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                    RatingStars(rating = rating, onRate = onSetRating, size = 24.dp)
                }
            }
            SheetAction(Icons.Rounded.Timer, "Temporizador de apagado", {
                showMore = false
                onOpenSleepTimer()
            })
            SheetAction(Icons.Rounded.GraphicEq, "Ecualizador y efectos", {
                showMore = false
                onOpenEqualizer()
            })
            SheetAction(Icons.Rounded.Speed, "Velocidad y tono", {
                showMore = false
                showTuning = true
            })
            if (track != null) {
                if (!track.isCueTrack) {
                    SheetAction(Icons.Rounded.Lyrics, "Editar letra (LRC)", {
                        showMore = false
                        onEditLyrics(track)
                    })
                }
                if (track.canEditTags) {
                    SheetAction(Icons.Rounded.Edit, "Editar etiquetas", {
                        showMore = false
                        onEditTags(track)
                    })
                }
                SheetAction(Icons.Rounded.Info, "Información técnica", {
                    showMore = false
                    onShowInfo(track)
                })
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    if (showTuning) {
        SurcoSheet(onDismiss = { showTuning = false }) {
            SheetTitle("Velocidad y tono")
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
                Text(
                    text = "Velocidad ${String.format(Locale.US, "%.2f", settings.speed)}× · Tono ${String.format(Locale.US, "%+.1f", settings.pitchSemitones)} semitonos",
                    style = MaterialTheme.typography.titleMedium,
                    color = CopperBright,
                )
                Spacer(Modifier.height(6.dp))
                Text("Velocidad", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Slider(
                    value = settings.speed,
                    onValueChange = { raw -> onSetSpeed((raw * 20f).toInt() / 20f) },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = Copper, activeTrackColor = Copper, inactiveTrackColor = Surface3),
                )
                Text("Tono", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Slider(
                    value = settings.pitchSemitones,
                    onValueChange = { raw -> onSetPitch(raw) },
                    valueRange = -12f..12f,
                    colors = SliderDefaults.colors(thumbColor = Copper, activeTrackColor = Copper, inactiveTrackColor = Surface3),
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    PillButton(
                        text = "Restablecer",
                        onClick = onResetTuning,
                        enabled = tuningActive,
                        style = PillStyle.Tonal,
                        modifier = Modifier.weight(1f),
                    )
                    PillButton(
                        text = "Listo",
                        onClick = { showTuning = false },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "La velocidad y el tono se aplican con el procesador de ExoPlayer en tiempo real. La velocidad cambia el ritmo sin alterar la altura; el tono cambia la altura sin tocar la duración.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showSaveQueue) {
        val suggested = remember { "Cola de " + SimpleDateFormat("d MMM, HH:mm", Locale("es", "ES")).format(Date()) }
        SaveQueueDialog(
            suggestedName = suggested,
            onConfirm = { name ->
                if (onSaveQueue(name)) {
                    showSaveQueue = false
                    showQueue = false
                }
            },
            onDismiss = { showSaveQueue = false },
        )
    }
}

@Composable
private fun AbButton(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    active -> Copper.copy(alpha = 0.22f)
                    else -> Surface2
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                danger -> Danger
                active -> CopperBright
                else -> TextPrimary
            },
            maxLines = 1,
        )
    }
}

@Composable
private fun SpectrumStrip(active: Boolean, modifier: Modifier = Modifier) {
    var bars by remember { mutableStateOf(FloatArray(SpectrumBus.BANDS)) }
    LaunchedEffect(active) {
        if (!active) {
            bars = FloatArray(SpectrumBus.BANDS)
            return@LaunchedEffect
        }
        while (true) {
            bars = SpectrumBus.snapshot()
            delay(40L)
        }
    }
    Canvas(modifier) {
        val count = bars.size
        if (count == 0) return@Canvas
        val gap = 3.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
        for (i in 0 until count) {
            val level = bars[i].coerceIn(0f, 1f)
            val barHeight = (size.height * (0.06f + level * 0.94f)).coerceAtLeast(2.dp.toPx())
            val x = i * (barWidth + gap)
            val color = if (i % 3 == 0) Sage.copy(alpha = 0.85f) else Copper.copy(alpha = 0.9f)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun SeekBar(player: PlayerUiState, onSeek: (Long) -> Unit) {
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val duration = player.durationMs
    LaunchedEffect(player.trackId) { dragValue = null }

    val fraction = when {
        dragValue != null -> dragValue!!
        duration > 0L -> (player.positionMs.toFloat() / duration).coerceIn(0f, 1f)
        else -> 0f
    }
    val shownPosition = if (dragValue != null && duration > 0L) {
        (dragValue!! * duration).toLong()
    } else {
        player.positionMs
    }

    Column {
        Slider(
            value = fraction,
            onValueChange = { dragValue = it },
            onValueChangeFinished = {
                val target = dragValue
                dragValue = null
                if (target != null && duration > 0L) onSeek((target * duration).toLong())
            },
            enabled = duration > 0L,
            colors = SliderDefaults.colors(
                thumbColor = Copper,
                activeTrackColor = Copper,
                inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                disabledThumbColor = Copper.copy(alpha = 0.4f),
                disabledActiveTrackColor = Copper.copy(alpha = 0.4f),
                disabledInactiveTrackColor = Color.White.copy(alpha = 0.1f),
            ),
            modifier = Modifier.fillMaxWidth().height(32.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
            Text(formatDuration(shownPosition), style = MaterialTheme.typography.labelMedium, color = if (dragValue != null) Copper else TextSecondary)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(duration), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        }
    }
}

@Composable
private fun LyricsSheet(
    track: Track,
    positionMs: Long,
    offsetMs: Int,
    onOffset: (Int) -> Unit,
    onSeek: (Long) -> Unit,
    onEditLyrics: () -> Unit,
    onDismiss: () -> Unit,
) {
    val lyrics by produceState<InitialLyrics>(initialValue = InitialLyrics.Loading, key1 = track.id, key2 = track.modifiedMs, key3 = track.embeddedLyrics) {
        value = withContext(Dispatchers.IO) {
            InitialLyrics.Loaded(runCatching { LyricsLoader.load(track) }.getOrDefault(ParsedLyrics()))
        }
    }
    val canEdit = !track.isCueTrack
    SurcoSheet(onDismiss = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Overline("Letras")
                Spacer(Modifier.height(3.dp))
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (canEdit) {
                SurcoIconButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = "Editar letra",
                    onClick = onEditLyrics,
                    tint = Copper,
                    size = 40.dp,
                    iconSize = 21.dp,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        when (val current = lyrics) {
            InitialLyrics.Loading -> Box(Modifier.fillMaxWidth().height(160.dp))
            is InitialLyrics.Loaded -> {
                val parsed = current.lyrics
                when {
                    parsed.synced && parsed.lines.isNotEmpty() -> {
                        OffsetRow(offsetMs = offsetMs, onOffset = onOffset)
                        SyncedLyricsView(
                            parsed = parsed,
                            positionMs = (positionMs + offsetMs).coerceAtLeast(0L),
                            onSeek = { lineMs -> onSeek((lineMs - offsetMs).coerceAtLeast(0L)) },
                        )
                    }
                    !parsed.plain.isNullOrBlank() -> {
                        OffsetRow(offsetMs = offsetMs, onOffset = onOffset)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 22.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = parsed.plain,
                                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 28.sp),
                                color = TextPrimary,
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                    else -> if (canEdit) {
                        EmptyState(
                            icon = Icons.Rounded.Subtitles,
                            title = "Sin letras para esta pista",
                            message = "Escribe la letra con el editor LRC (con marcas de tiempo o en texto plano) y se guardará como archivo .lrc junto al audio. También puedes incrustarla desde el editor de etiquetas.",
                            actionText = "Escribir letra",
                            onAction = onEditLyrics,
                        )
                    } else {
                        EmptyState(
                            icon = Icons.Rounded.Subtitles,
                            title = "Sin letras para esta pista",
                            message = "Las pistas de una hoja CUE comparten el archivo .lrc de la imagen. Añade un .lrc con el mismo nombre que el audio y marcas de tiempo contadas desde el inicio del archivo; Surco recorta la letra que cae dentro de cada pista.",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OffsetRow(offsetMs: Int, onOffset: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = when {
                offsetMs == 0 -> "Sin desfase"
                offsetMs > 0 -> "Letra adelantada ${String.format(Locale.US, "%.2f", offsetMs / 1000.0)} s"
                else -> "Letra atrasada ${String.format(Locale.US, "%.2f", -offsetMs / 1000.0)} s"
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (offsetMs == 0) TextMuted else Copper,
            modifier = Modifier.weight(1f),
        )
        if (offsetMs != 0) {
            Text(
                text = "0",
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onOffset(0) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        Text(
            text = "−0,25 s",
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary,
            modifier = Modifier
                .clip(CircleShape)
                .background(Surface2)
                .clickable { onOffset((offsetMs - 250).coerceIn(-10_000, 10_000)) }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "+0,25 s",
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary,
            modifier = Modifier
                .clip(CircleShape)
                .background(Surface2)
                .clickable { onOffset((offsetMs + 250).coerceIn(-10_000, 10_000)) }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

private sealed interface InitialLyrics {
    data object Loading : InitialLyrics
    data class Loaded(val lyrics: ParsedLyrics) : InitialLyrics
}

@Composable
private fun SyncedLyricsView(
    parsed: ParsedLyrics,
    positionMs: Long,
    onSeek: (Long) -> Unit,
) {
    val listState = rememberLazyListState()
    val currentIndex = parsed.currentLineIndex(positionMs - 250L)
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0) {
            runCatching { listState.animateScrollToItem(index = (currentIndex - 2).coerceAtLeast(0)) }
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
    ) {
        itemsIndexed(parsed.lines) { index, line ->
            val isCurrent = index == currentIndex
            val isPast = index < currentIndex
            val text = when {
                line.text.isBlank() -> AnnotatedString("· · ·")
                isCurrent && line.hasWordTiming -> karaokeText(line, positionMs)
                else -> AnnotatedString(line.text)
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = if (isCurrent) 21.sp else 17.sp,
                    lineHeight = if (isCurrent) 28.sp else 24.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                ),
                color = when {
                    isCurrent && !line.hasWordTiming -> CopperBright
                    isCurrent -> TextPrimary
                    isPast -> TextMuted
                    else -> TextSecondary
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSeek(line.timeMs) }
                    .padding(vertical = 7.dp),
            )
        }
    }
}

private fun karaokeText(line: LyricLine, positionMs: Long): AnnotatedString = buildAnnotatedString {
    for ((segment, sung) in lyricHighlightSegments(line, positionMs)) {
        withStyle(SpanStyle(color = if (sung) CopperBright else TextMuted)) {
            append(segment)
        }
    }
}

@Composable
private fun QueueSheet(
    queue: List<QueueItem>,
    currentIndex: Int,
    isPlaying: Boolean,
    onPlay: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onSaveQueue: () -> Unit,
    onDismiss: () -> Unit,
) {
    SurcoSheet(onDismiss = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Overline("Cola de reproducción")
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${queue.size} ${if (queue.size == 1) "pista" else "pistas"}",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            }
            if (queue.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onSaveQueue)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = Copper, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Guardar", style = MaterialTheme.typography.labelLarge, color = Copper)
                    }
                    Text(
                        text = "Vaciar",
                        style = MaterialTheme.typography.labelLarge,
                        color = Danger,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onClear)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
        if (queue.isEmpty()) {
            Text(
                text = "La cola está vacía. Elige una pista o un álbum para empezar a escuchar.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 470.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                itemsIndexed(queue, key = { index, item -> "$index-${item.mediaId}" }) { index, item ->
                    val isCurrent = index == currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlay(index) }
                            .padding(start = 22.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isCurrent) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Copper,
                                modifier = Modifier.size(18.dp).padding(end = 2.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Text(
                                text = (index + 1).toString().padStart(2, '0'),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextMuted,
                                modifier = Modifier.width(26.dp),
                            )
                        }
                        CoverArt(item.artPath, 38.dp, corner = 9.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                                color = if (isCurrent) Copper else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(formatDuration(item.durationMs), style = MaterialTheme.typography.labelMedium, color = TextMuted)
                        SurcoIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Quitar de la cola",
                            onClick = { onRemove(index) },
                            tint = TextMuted,
                            size = 36.dp,
                            iconSize = 18.dp,
                        )
                    }
                }
            }
        }
    }
}

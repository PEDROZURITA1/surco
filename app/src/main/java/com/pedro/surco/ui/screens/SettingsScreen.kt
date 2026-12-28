package com.pedro.surco.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pedro.surco.BuildConfig
import com.pedro.surco.data.AppSettings
import com.pedro.surco.data.AudioOutputDevice
import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.data.SettingsStore
import com.pedro.surco.data.formatTotalDuration
import com.pedro.surco.playback.EqSettings
import com.pedro.surco.playback.EqualizerController
import com.pedro.surco.playback.SleepTimerState
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.SurcoChip
import com.pedro.surco.ui.components.SurcoDivider
import com.pedro.surco.ui.components.SurcoRow
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.OnCopper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Sage
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.Surface3
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val UI_SCALE_OPTIONS = listOf(0.85f to "Compacta", 1f to "Normal", 1.15f to "Grande", 1.3f to "Muy grande")
private val FADE_OPTIONS = listOf(0 to "Sin fundido", 2000 to "2 s", 4000 to "4 s", 8000 to "8 s", 12000 to "12 s")

@Composable
fun SettingsScreen(
    library: LibraryUiState,
    settings: AppSettings,
    eq: EqSettings,
    preferredOutputId: Int,
    devices: List<AudioOutputDevice>,
    scrobblePending: Int,
    timer: SleepTimerState,
    minutesLeft: Int,
    hasStorage: Boolean,
    hasNotifications: Boolean,
    musicFolder: String?,
    onOpenEqualizer: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenFolderPicker: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onRescan: () -> Unit,
    onRequestStorage: () -> Unit,
    onRequestNotifications: () -> Unit,
    onSetSkipSilence: (Boolean) -> Unit,
    onSetFadeMs: (Int) -> Unit,
    onSetHeadsetClicks: (Boolean) -> Unit,
    onSetLyricsInNotification: (Boolean) -> Unit,
    onSetAmoled: (Boolean) -> Unit,
    onSetUiScale: (Float) -> Unit,
    onSetVisualizer: (Boolean) -> Unit,
    onSetAutoRescan: (Boolean) -> Unit,
    onSetScrobbleBroadcast: (Boolean) -> Unit,
    onSetLyricsOffset: (Int) -> Unit,
    onResetTuning: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenScrobble: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenBatchTag: () -> Unit,
) {
    val outputLabel = if (preferredOutputId == SettingsStore.AUTO_OUTPUT_ID) {
        "Automática"
    } else {
        devices.firstOrNull { it.id == preferredOutputId }?.name ?: "Automática"
    }
    val scanLabel = if (library.scanning) {
        "Analizando…"
    } else if (library.lastScanMs > 0L) {
        val fmt = SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("es-ES"))
        val summary = "${library.tracks.size} ${if (library.tracks.size == 1) "pista" else "pistas"} · ${formatTotalDuration(library.totalDurationMs)}"
        "$summary · ${fmt.format(Date(library.lastScanMs))}"
    } else {
        "Todavía no se ha escaneado la biblioteca"
    }
    val timerLabel = when {
        timer.mode == com.pedro.surco.playback.SleepTimerMode.END_OF_TRACK -> "Se pausará al final de la pista"
        timer.mode == com.pedro.surco.playback.SleepTimerMode.END_OF_ALBUM -> "Se pausará al final del álbum"
        timer.mode == com.pedro.surco.playback.SleepTimerMode.TRACKS -> "Se pausará tras ${timer.tracks} pistas"
        timer.active -> "Se pausará en $minutesLeft min"
        else -> "Apagado"
    }
    val folderDir = musicFolder?.let { File(it) }
    val customFolderActive = folderDir != null && folderDir.isDirectory
    val folderLabel = when {
        musicFolder == null -> "Toda la biblioteca · almacenamiento interno y tarjetas SD"
        customFolderActive -> "Solo «${folderDir?.name?.ifBlank { musicFolder } ?: musicFolder}» · $musicFolder"
        else -> "Carpeta no disponible · $musicFolder"
    }
    val tuningActive = abs(settings.speed - 1f) > 0.001f || abs(settings.pitchSemitones) > 0.01f
    val tuningLabel = if (tuningActive) {
        String.format(
            Locale("es", "ES"),
            "Velocidad %.2f× · Tono %+.1f semitonos · se ajusta desde el reproductor",
            settings.speed,
            settings.pitchSemitones,
        )
    } else {
        "Normal · se ajusta desde el reproductor"
    }
    val scrobbleLabel = when {
        scrobblePending > 0 -> "$scrobblePending ${if (scrobblePending == 1) "reproducción pendiente" else "reproducciones pendientes"} de enviar"
        settings.scrobbleBroadcast -> "Last.fm, ListenBrainz o broadcast local activado"
        else -> "Last.fm, ListenBrainz o broadcast local"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 16.dp)) {
            Text("Ajustes", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text("Audio, reproducción, apariencia y biblioteca", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }

        SettingsCard {
            Overline("Audio", modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            SurcoRow(
                icon = Icons.Rounded.GraphicEq,
                title = "Ecualizador y efectos",
                subtitle = (if (eq.enabled) "Activado" else "Desactivado") + " · " + EqualizerController.presetName(eq.presetId),
                onClick = onOpenEqualizer,
            )
            SurcoRow(
                icon = Icons.Rounded.Headphones,
                title = "Salida de audio",
                subtitle = outputLabel,
                onClick = onOpenAudioOutput,
            )
            SurcoRow(
                icon = Icons.Rounded.Timer,
                title = "Temporizador de apagado",
                subtitle = timerLabel,
                onClick = onOpenSleepTimer,
                tint = if (timer.active) Sage else Copper,
            )
            SurcoRow(
                icon = Icons.Rounded.CloudUpload,
                title = "Scrobbling",
                subtitle = scrobbleLabel,
                onClick = onOpenScrobble,
            )
            if (settings.scrobbleBroadcast) {
                ToggleRow(
                    title = "Avisar por broadcast local",
                    subtitle = "Envía los avisos clásicos de Android (com.android.music.metachanged, playstatechanged, playbackcomplete y queuechanged) con los datos de cada pista para apps externas de scrobbling. No sale a internet por sí solo.",
                    checked = settings.scrobbleBroadcast,
                    onChange = onSetScrobbleBroadcast,
                )
            } else {
                ToggleRow(
                    title = "Avisar por broadcast local",
                    subtitle = "Desactivado: ninguna app externa recibe los datos de reproducción.",
                    checked = false,
                    onChange = onSetScrobbleBroadcast,
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        SettingsCard {
            Overline("Reproducción", modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            ToggleRow(
                title = "Saltar silencios",
                subtitle = "ExoPlayer acelera los tramos en silencio del archivo, útil en grabaciones en directo.",
                checked = settings.skipSilence,
                onChange = onSetSkipSilence,
            )
            SurcoDivider()
            Text(
                text = "Fundido entre pistas",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
            )
            Text(
                text = "Baja el volumen al final de cada pista y lo sube al principio de la siguiente.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FADE_OPTIONS.forEach { (ms, label) ->
                    SurcoChip(
                        text = label,
                        selected = settings.fadeMs == ms,
                        onClick = { onSetFadeMs(ms) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            SurcoDivider()
            ToggleRow(
                title = "Botón de auriculares",
                subtitle = "Con auriculares de un solo botón: un clic pausa o reanuda, dos clics saltan a la siguiente pista y tres vuelven a la anterior.",
                checked = settings.headsetClicks,
                onChange = onSetHeadsetClicks,
            )
            SurcoDivider()
            ToggleRow(
                title = "Letra en la notificación",
                subtitle = "Muestra la línea actual de la letra sincronizada en la notificación y en la pantalla de bloqueo.",
                checked = settings.lyricsInNotification,
                onChange = onSetLyricsInNotification,
            )
            SurcoDivider()
            ToggleRow(
                title = "Visualizador de espectro",
                subtitle = "Barras de frecuencias bajo la portada en el reproductor a pantalla completa.",
                checked = settings.visualizer,
                onChange = onSetVisualizer,
            )
            SurcoDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Velocidad y tono", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(tuningLabel, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                if (tuningActive) {
                    SurcoChip(text = "Restablecer", selected = false, onClick = onResetTuning)
                }
            }
            SurcoDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Desfase de letras", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            settings.lyricsOffsetMs == 0 -> "Sin desfase"
                            settings.lyricsOffsetMs > 0 -> "Letra adelantada ${String.format(Locale.US, "%.2f", settings.lyricsOffsetMs / 1000.0)} s"
                            else -> "Letra atrasada ${String.format(Locale.US, "%.2f", -settings.lyricsOffsetMs / 1000.0)} s"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                SurcoChip(text = "−0,25 s", selected = false, onClick = { onSetLyricsOffset(settings.lyricsOffsetMs - 250) })
                Spacer(Modifier.width(6.dp))
                SurcoChip(text = "+0,25 s", selected = false, onClick = { onSetLyricsOffset(settings.lyricsOffsetMs + 250) })
            }
            Spacer(Modifier.height(4.dp))
        }

        Spacer(Modifier.height(18.dp))

        SettingsCard {
            Overline("Apariencia", modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            ToggleRow(
                title = "Negro puro (AMOLED)",
                subtitle = "Sustituye el fondo grafito por negro #000000 para ahorrar batería en pantallas OLED.",
                checked = settings.amoled,
                onChange = onSetAmoled,
            )
            SurcoDivider()
            Text(
                text = "Escala de la interfaz",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
            )
            Text(
                text = "Agranda o reduce textos, botones y listas al instante.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                UI_SCALE_OPTIONS.forEach { (scale, label) ->
                    SurcoChip(
                        text = label,
                        selected = abs(settings.uiScale - scale) < 0.01f,
                        onClick = { onSetUiScale(scale) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        Spacer(Modifier.height(18.dp))

        SettingsCard {
            Overline("Biblioteca", modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            SurcoRow(
                icon = Icons.Rounded.Folder,
                title = "Carpeta de música",
                subtitle = folderLabel,
                onClick = onOpenFolderPicker,
                tint = if (customFolderActive) Sage else Copper,
            )
            SurcoRow(
                icon = Icons.Rounded.Refresh,
                title = if (library.scanning) "Analizando biblioteca…" else "Volver a escanear",
                subtitle = scanLabel,
                onClick = { if (!library.scanning) onRescan() },
            )
            ToggleRow(
                title = "Analizar al volver a la app",
                subtitle = "Busca archivos nuevos o quitados cada vez que Surco pasa a primer plano.",
                checked = settings.autoRescan,
                onChange = onSetAutoRescan,
            )
            SurcoRow(
                icon = Icons.Rounded.Download,
                title = "Descargar por URL",
                subtitle = "Guarda archivos en Music/Surco",
                onClick = onOpenDownloads,
            )
            SurcoRow(
                icon = Icons.Rounded.EditNote,
                title = "Etiquetado por lotes",
                subtitle = "Aplica género, año, artista de álbum o comentario a toda una carpeta FLAC",
                onClick = onOpenBatchTag,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Formatos compatibles: FLAC, MP3, M4A/AAC, OGG, Opus, WAV y AIFF. Surco no descarga de servicios de streaming.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        SettingsCard {
            Overline("Tus datos", modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            SurcoRow(
                icon = Icons.Rounded.BarChart,
                title = "Estadísticas de escucha",
                subtitle = "Más escuchadas, artistas favoritos, calificaciones e historial",
                onClick = onOpenStats,
            )
            SurcoRow(
                icon = Icons.Rounded.Backup,
                title = "Copia de seguridad",
                subtitle = "Exporta o restaura listas, ajustes, ecualizador y scrobbling en un ZIP",
                onClick = onOpenBackup,
            )
            SurcoRow(
                icon = Icons.Rounded.DarkMode,
                title = "Privacidad",
                subtitle = "Todo se guarda en el teléfono. Nada sale de él salvo las descargas que pides y el scrobbling que actives.",
                tint = Sage,
            )
        }

        Spacer(Modifier.height(18.dp))

        SettingsCard {
            Overline("Permisos", modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            SurcoRow(
                icon = Icons.Rounded.FolderOpen,
                title = "Acceso a archivos y música",
                subtitle = if (hasStorage) "Concedido" else "Necesario para escanear y editar etiquetas",
                onClick = { onRequestStorage() },
                tint = if (hasStorage) Sage else Copper,
                trailing = {
                    StatusChip(if (hasStorage) "Activo" else "Conceder", granted = hasStorage)
                },
            )
            SurcoDivider()
            SurcoRow(
                icon = Icons.Rounded.Notifications,
                title = "Notificaciones",
                subtitle = if (hasNotifications) "Los controles aparecen en la barra de estado" else "Opcional, para ver los controles de reproducción",
                onClick = { if (!hasNotifications) onRequestNotifications() },
                tint = if (hasNotifications) Sage else Copper,
                trailing = {
                    StatusChip(if (hasNotifications) "Activo" else "Permitir", granted = hasNotifications)
                },
            )
        }

        Spacer(Modifier.height(18.dp))

        SettingsCard {
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Overline("Acerca de Surco")
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Surface2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Copper, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Surco ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("Reproductor local de alta calidad", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Surco lee la música guardada en tu teléfono y en tarjetas SD. No hay cuentas, anuncios ni rastreo, y ningún dato sale del dispositivo salvo la descarga que pidas o el scrobbling que actives tú. La descarga por URL solo sirve para bajar archivos de audio que tú elijas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Start,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Widget de inicio: mantén pulsado el escritorio, entra en «Widgets» y busca Surco. Hay tres tamaños: controles completos, compacto y botón de reproducción. Los atajos del icono de la app abren Favoritos, Aleatorio y Estadísticas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Surface1)
            .border(1.dp, Outline.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
            .padding(horizontal = 8.dp, vertical = 14.dp),
    ) {
        content()
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnCopper,
                checkedTrackColor = Copper,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = Surface3,
                uncheckedBorderColor = Outline,
            ),
        )
    }
}

@Composable
private fun StatusChip(text: String, granted: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (granted) Sage.copy(alpha = 0.14f) else Copper.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (granted) Sage else Copper,
        )
    }
}

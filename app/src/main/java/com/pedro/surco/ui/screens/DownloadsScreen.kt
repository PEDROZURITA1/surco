package com.pedro.surco.ui.screens

import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.DownloadEntry
import com.pedro.surco.data.DownloadRepository
import com.pedro.surco.data.DownloadStartResult
import com.pedro.surco.data.formatBytes
import com.pedro.surco.ui.components.EmptyState
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.SurcoIconButton
import com.pedro.surco.ui.components.SurcoTopBar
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
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun DownloadsScreen(
    repository: DownloadRepository,
    musicFolder: String?,
    onDownloadFinished: () -> Unit,
    onPlayEntry: (DownloadEntry) -> Unit,
    onBack: () -> Unit,
) {
    val downloadDir = remember {
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Surco")
    }
    // Las descargas siempre caen en Music/Surco. Si la biblioteca está limitada a otra carpeta,
    // el archivo se podrá reproducir desde aquí pero no aparecerá en la biblioteca.
    val outsideLibrary = remember(musicFolder) {
        val chosen = musicFolder?.let { File(it) } ?: return@remember false
        val chosenPath = runCatching { chosen.canonicalPath }.getOrDefault(chosen.absolutePath)
            .trimEnd(File.separatorChar) + File.separator
        val targetPath = runCatching { downloadDir.canonicalPath }.getOrDefault(downloadDir.absolutePath)
        !targetPath.startsWith(chosenPath)
    }
    var url by remember { mutableStateOf("") }
    val entries by repository.entries.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    // Avisa al resto de la app solo cuando una descarga termina mientras esta pantalla está
    // abierta; las que ya estaban completadas de sesiones anteriores no provocan otro escaneo.
    LaunchedEffect(repository) {
        var initialized = false
        var knownCompletedIds = emptySet<Long>()
        repository.entries.collect { current ->
            val completedNow = current.asSequence()
                .filter { it.status == DownloadRepository.STATUS_SUCCESSFUL }
                .map { it.id }
                .toSet()
            if (initialized && (completedNow - knownCompletedIds).isNotEmpty()) {
                onDownloadFinished()
            }
            knownCompletedIds = completedNow
            initialized = true
        }
    }

    // Los avisos de inicio (por ejemplo «Leyendo la lista M3U…») se borran solos; los errores
    // se quedan hasta que se edita el campo o se envía otra descarga.
    LaunchedEffect(message, messageIsError) {
        val current = message
        if (current != null && !messageIsError) {
            delay(5000)
            if (message == current) message = null
        }
    }

    fun submit() {
        val result = repository.enqueueFromInput(url)
        when (result) {
            is DownloadStartResult.Started -> {
                url = ""
                message = if (result.id == 0L) result.fileName else "Descarga iniciada: ${result.fileName}"
                messageIsError = false
            }
            is DownloadStartResult.Error -> {
                message = result.message
                messageIsError = true
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(title = "Descargar por URL", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Surface1)
                    .border(1.dp, Outline.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                    .padding(16.dp),
            ) {
                Overline("Enlace o lista M3U")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (outsideLibrary) {
                        "Pega la dirección de un archivo de audio (.flac, .mp3, .m4a, .ogg, .opus, .wav o .aiff), un enlace a una lista .m3u/.m3u8 o el texto de una lista M3U. Se descargará en Music/Surco. Como tu biblioteca está limitada a otra carpeta, el archivo no se añadirá a ella; podrás reproducirlo desde esta pantalla."
                    } else {
                        "Pega la dirección de un archivo de audio (.flac, .mp3, .m4a, .ogg, .opus, .wav o .aiff), un enlace a una lista .m3u/.m3u8 o el texto de una lista M3U. Se descargará en Music/Surco y se añadirá a tu biblioteca al terminar."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        if (messageIsError) message = null
                    },
                    // Varias líneas para que quepa una lista M3U pegada; con ImeAction.Done
                    // el botón del teclado sigue enviando en lugar de meter un salto.
                    minLines = 1,
                    maxLines = 6,
                    placeholder = { Text("https://ejemplo.com/cancion.flac", color = TextMuted) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (url.isNotBlank()) submit() }),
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
                // HTTP sin cifrar solo tiene sentido en tu red local: fuera de ella, aviso claro.
                if (url.trim().startsWith("http://", ignoreCase = true) && !DownloadRepository.isLocalHttpUrl(url)) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Este enlace usa HTTP sin cifrar en un servidor público: la descarga y la lista pueden ser interceptadas o modificadas en el camino. Si el servidor admite HTTPS, usa https://.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Copper,
                    )
                }
                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = "Descargar",
                    onClick = { submit() },
                    icon = Icons.Rounded.Download,
                    enabled = url.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    height = 46.dp,
                )
                message?.let { text ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (messageIsError) Danger else Sage,
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Descargas",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (entries.isNotEmpty()) {
                    Text(
                        text = "${entries.size} ${if (entries.size == 1) "archivo" else "archivos"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            if (entries.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.Download,
                    title = "Sin descargas",
                    message = "Los archivos que descargues aparecerán aquí con su progreso. Se guardan en la carpeta Music/Surco del almacenamiento interno.",
                )
            } else {
                entries.forEach { entry ->
                    DownloadCard(
                        entry = entry,
                        onRemove = { repository.remove(entry.id) },
                        onRetry = { repository.retry(entry.id) },
                        onPause = { repository.pause(entry.id) },
                        onResume = { repository.resume(entry.id) },
                        onPlay = { onPlayEntry(entry) },
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun DownloadCard(
    entry: DownloadEntry,
    onRemove: () -> Unit,
    onRetry: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onPlay: () -> Unit,
) {
    val failed = entry.status == DownloadRepository.STATUS_FAILED
    val successful = entry.status == DownloadRepository.STATUS_SUCCESSFUL
    val paused = entry.status == DownloadRepository.STATUS_PAUSED
    val running = entry.status == DownloadRepository.STATUS_RUNNING || entry.status == DownloadRepository.STATUS_PENDING
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Surface1)
            .border(
                1.dp,
                when {
                    successful -> Sage.copy(alpha = 0.35f)
                    failed -> Danger.copy(alpha = 0.35f)
                    else -> Outline.copy(alpha = 0.6f)
                },
                RoundedCornerShape(20.dp),
            )
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Surface2),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    running -> CircularProgressIndicator(color = Copper, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    successful -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Sage, modifier = Modifier.size(22.dp))
                    failed -> Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Danger, modifier = Modifier.size(22.dp))
                    else -> Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Copper, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.title.ifBlank { "Archivo de audio" },
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = DownloadRepository.statusLabel(entry),
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        failed -> Danger
                        successful -> Sage
                        else -> TextSecondary
                    },
                )
            }
            if (successful) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Copper)
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = com.pedro.surco.ui.theme.OnCopper, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(4.dp))
            } else if (failed) {
                SurcoIconButton(Icons.Rounded.Refresh, "Reintentar descarga", onRetry, tint = Copper, size = 38.dp, iconSize = 21.dp)
            } else if (paused) {
                SurcoIconButton(Icons.Rounded.PlayArrow, "Reanudar descarga", onResume, tint = Copper, size = 38.dp, iconSize = 22.dp)
            } else if (running) {
                SurcoIconButton(Icons.Rounded.Pause, "Pausar descarga", onPause, tint = TextSecondary, size = 38.dp, iconSize = 21.dp)
            }
            SurcoIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = if (running) "Cancelar descarga" else "Quitar de la lista",
                onClick = onRemove,
                tint = TextSecondary,
                size = 38.dp,
                iconSize = 20.dp,
            )
        }
        if (!entry.playlist && (entry.status == DownloadRepository.STATUS_RUNNING || entry.status == DownloadRepository.STATUS_PAUSED)) {
            val fraction = if (entry.totalBytes > 0L) {
                (entry.downloadedBytes.toFloat() / entry.totalBytes).coerceIn(0f, 1f)
            } else 0f
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { fraction },
                color = Copper,
                trackColor = Surface3,
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
            )
            Spacer(Modifier.height(6.dp))
            val bytesText = if (entry.totalBytes > 0L) {
                "${formatBytes(entry.downloadedBytes)} de ${formatBytes(entry.totalBytes)}"
            } else {
                formatBytes(entry.downloadedBytes)
            }
            Text(bytesText, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
}

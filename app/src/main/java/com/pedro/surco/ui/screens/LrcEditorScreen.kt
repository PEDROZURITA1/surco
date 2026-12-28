package com.pedro.surco.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatClear
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedro.surco.data.LrcEditor
import com.pedro.surco.data.LyricsLoader
import com.pedro.surco.data.LyricsParser
import com.pedro.surco.data.Track
import com.pedro.surco.data.formatDuration
import com.pedro.surco.playback.PlayerUiState
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.PillStyle
import com.pedro.surco.ui.components.SurcoIconButton
import com.pedro.surco.ui.components.SurcoTopBar
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.CopperBright
import com.pedro.surco.ui.theme.Danger
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LrcEditorScreen(
    track: Track,
    player: PlayerUiState,
    onSave: (String) -> Unit,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    val initial by produceState<String?>(initialValue = null, track.id, track.modifiedMs) {
        value = withContext(Dispatchers.IO) { LyricsLoader.editableText(track) }
    }
    var editor by remember { mutableStateOf<TextFieldValue?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var dirty by remember { mutableStateOf(false) }

    LaunchedEffect(initial) {
        if (initial != null && editor == null) editor = TextFieldValue(initial.orEmpty(), TextRange(0))
    }

    val value = editor
    val parsed = remember(value?.text) { LyricsParser.parse(value?.text) }
    val isCurrentTrack = player.trackId == track.id

    Column(Modifier.fillMaxSize().imePadding()) {
        SurcoTopBar(
            title = "Editor LRC",
            subtitle = track.title,
            onBack = onBack,
            actions = {
                SurcoIconButton(
                    icon = Icons.Rounded.Check,
                    contentDescription = "Guardar letra",
                    onClick = {
                        val text = value?.text.orEmpty()
                        onSave(text)
                        onBack()
                    },
                    tint = Copper,
                    enabled = value != null,
                )
            },
        )
        if (value == null) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(color = Copper)
                Spacer(Modifier.height(12.dp))
                Text("Leyendo la letra actual…", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            return@Column
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Surface1)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "Escribe o pega la letra, coloca el cursor en una línea y pulsa «Estampar línea» para poner delante la marca [mm:ss.cc] con la posición actual.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isCurrentTrack) "Posición actual: ${formatDuration(player.positionMs)}" else "La pista no está sonando ahora mismo; abre el reproductor y dale al play para estampar con precisión.",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isCurrentTrack) CopperBright else TextMuted,
                        modifier = Modifier.weight(1f),
                    )
                    if (isCurrentTrack) {
                        Text("${player.positionMs / 1000.0}s", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = value,
                onValueChange = {
                    editor = it
                    dirty = true
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 300.dp, max = 520.dp),
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 22.sp, color = TextPrimary),
                placeholder = {
                    Text(
                        "Pega aquí la letra. Un ejemplo:\n\n[00:12.50] Primera línea\n[00:18.20] Segunda línea",
                        color = TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Copper,
                    unfocusedBorderColor = Outline,
                    cursorColor = Copper,
                    focusedContainerColor = Surface2,
                    unfocusedContainerColor = Surface2,
                ),
                shape = RoundedCornerShape(16.dp),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillButton(
                    text = "Estampar línea",
                    onClick = {
                        val current = editor ?: return@PillButton
                        val pos = if (isCurrentTrack) player.positionMs else 0L
                        if (!isCurrentTrack) {
                            onToast("Reproduce la pista para estampar con la posición real")
                        }
                        val result = LrcEditor.stampAtCursor(current.text, current.selection.start, pos)
                        if (result.changed) {
                            editor = TextFieldValue(result.text, TextRange(result.cursor))
                            dirty = true
                            onToast("Marca puesta: ${LrcEditor.formatTimestamp(pos)}")
                        } else {
                            onToast("Coloca el cursor en una línea con texto")
                        }
                    },
                    icon = Icons.Rounded.Timer,
                    modifier = Modifier.weight(1f),
                )
                PillButton(
                    text = "Quitar marcas",
                    onClick = {
                        val current = editor ?: return@PillButton
                        val cleared = LrcEditor.clearTimestamps(current.text)
                        editor = TextFieldValue(cleared, TextRange(0))
                        dirty = true
                        onToast("Marcas de tiempo eliminadas")
                    },
                    icon = Icons.Rounded.FormatClear,
                    style = PillStyle.Tonal,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillButton(
                    text = "Guardar",
                    onClick = {
                        onSave(value.text)
                        onBack()
                    },
                    icon = Icons.Rounded.Check,
                    style = PillStyle.Tonal,
                    modifier = Modifier.weight(1f),
                )
                PillButton(
                    text = "Borrar letra",
                    onClick = { confirmDelete = true },
                    icon = Icons.Rounded.DeleteOutline,
                    style = PillStyle.Outline,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Surface1)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = when {
                        parsed.isEmpty -> "Vista previa: todavía no hay letra."
                        parsed.synced -> "Vista previa: ${parsed.lines.size} ${if (parsed.lines.size == 1) "línea sincronizada" else "líneas sincronizadas"}" +
                            if (parsed.hasWordTiming) " con tiempos por palabra (formato <mm:ss.xx>)." else "."
                        else -> "Vista previa: letra sin marcas de tiempo (se mostrará como texto plano)."
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = Copper,
                )
                Spacer(Modifier.height(6.dp))
                val preview = if (parsed.synced) parsed.lines.take(6).joinToString("\n") { "${formatDuration(it.timeMs)}  ${it.text}" }
                else value.text.lines().take(6).joinToString("\n")
                if (preview.isNotBlank()) {
                    Text(preview, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                if (parsed.synced && parsed.lines.size > 6) {
                    Text("…", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (dirty) "Hay cambios sin guardar. Al guardar se escribe ${track.fileNameWithoutExt()}.lrc junto al audio." else "La letra se guarda en un archivo .lrc junto al audio y tiene prioridad sobre la incrustada.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            Spacer(Modifier.height(28.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Surface1,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("¿Borrar la letra?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "Se eliminará el archivo .lrc de esta pista. La letra incrustada en el FLAC, si existe, volverá a mostrarse.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onSave("")
                    onBack()
                }) { Text("Borrar", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancelar", color = TextSecondary) }
            },
        )
    }
}

private fun Track.fileNameWithoutExt(): String = fileName.substringBeforeLast('.', fileName.ifBlank { "letra" })

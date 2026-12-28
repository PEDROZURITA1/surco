package com.pedro.surco.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.ui.components.EmptyState
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.SurcoChip
import com.pedro.surco.ui.components.SurcoTopBar
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Sage
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary

@Composable
fun BatchTagScreen(
    library: LibraryUiState,
    onApply: (folderPath: String, genre: String?, albumArtist: String?, year: Int?, comment: String?, onResult: (Int, Int) -> Unit) -> Unit,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    val folders = remember(library.folders) {
        library.folders.filter { folder -> folder.tracks.any { it.canEditTags } }
            .sortedBy { it.name.lowercase() }
    }
    var selectedPath by remember { mutableStateOf(folders.firstOrNull()?.path) }
    var genre by remember { mutableStateOf("") }
    var albumArtist by remember { mutableStateOf("") }
    var yearText by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val folder = folders.firstOrNull { it.path == selectedPath } ?: folders.firstOrNull()
    val editable = remember(folder) { folder?.tracks?.count { it.canEditTags } ?: 0 }
    val changes = buildList {
        if (genre.isNotBlank()) add("Género → ${genre.trim()}")
        if (albumArtist.isNotBlank()) add("Artista de álbum → ${albumArtist.trim()}")
        if (yearText.isNotBlank()) add("Año → ${yearText.trim()}")
        if (comment.isNotBlank()) add("Comentario → ${comment.trim()}")
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        SurcoTopBar(title = "Etiquetado por lotes", subtitle = "Mismos datos para toda una carpeta", onBack = onBack)
        if (folders.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Folder,
                title = "Sin carpetas editables",
                message = "Solo se pueden editar archivos FLAC sueltos. Las pistas que salen de una hoja CUE comparten archivo y no se tocan por lotes.",
                modifier = Modifier.padding(top = 40.dp),
            )
            return@Column
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Overline("Carpeta")
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(folders, key = { it.path }) { item ->
                    val active = item.path == folder?.path
                    SurcoChip(
                        text = "${item.name} (${item.tracks.count { it.canEditTags }})",
                        selected = active,
                        onClick = { selectedPath = item.path },
                    )
                }
            }
            if (folder != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = folder.path,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "Rellena solo los campos que quieras cambiar. Los que dejes vacíos conservarán el valor que ya tiene cada pista. No se modifican título, artista, número de pista ni letra.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(12.dp))
            BatchField("Género", genre, { genre = it })
            BatchField("Artista de álbum", albumArtist, { albumArtist = it })
            BatchField("Año", yearText, { input -> yearText = input.filter { it.isDigit() }.take(4) }, numeric = true)
            BatchField("Comentario", comment, { comment = it }, singleLine = false)

            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Surface1)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text("Resumen", style = MaterialTheme.typography.labelLarge, color = Copper)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (changes.isEmpty()) "Todavía no has indicado ningún cambio." else "Se aplicará a $editable ${if (editable == 1) "archivo FLAC" else "archivos FLAC"}:\n" + changes.joinToString("\n") { "· $it" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (changes.isEmpty()) TextMuted else TextPrimary,
                )
                val parsedYear = yearText.toIntOrNull()
                if (yearText.isNotBlank() && (parsedYear == null || parsedYear !in 1000..2999)) {
                    Spacer(Modifier.height(6.dp))
                    Text("El año debe tener cuatro cifras (por ejemplo, 1998).", style = MaterialTheme.typography.bodySmall, color = com.pedro.surco.ui.theme.Danger)
                }
            }
            Spacer(Modifier.height(14.dp))
            val yearValid = yearText.isBlank() || (yearText.toIntOrNull()?.let { it in 1000..2999 } == true)
            PillButton(
                text = if (busy) "Aplicando…" else "Aplicar a $editable ${if (editable == 1) "archivo" else "archivos"}",
                onClick = {
                    if (!yearValid) {
                        onToast("Revisa el año antes de aplicar")
                    } else if (changes.isEmpty() || folder == null) {
                        onToast("Rellena al menos un campo")
                    } else {
                        confirm = true
                    }
                },
                enabled = !busy && changes.isNotEmpty() && yearValid && folder != null,
                icon = Icons.Rounded.EditNote,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(28.dp))
        }
    }

    if (confirm && folder != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = Surface1,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("¿Aplicar a $editable archivos?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "Se reescribirán las etiquetas de $editable archivos FLAC dentro de «${folder.name}». Esta operación no se puede deshacer.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    busy = true
                    onApply(
                        folder.path,
                        genre.trim().takeIf { it.isNotEmpty() },
                        albumArtist.trim().takeIf { it.isNotEmpty() },
                        yearText.toIntOrNull(),
                        comment.trim().takeIf { it.isNotEmpty() },
                    ) { ok, _ ->
                        busy = false
                        if (ok > 0) onBack()
                    }
                }) { Text("Aplicar", color = Copper) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text("Cancelar", color = TextSecondary) }
            },
        )
    }
}

@Composable
private fun BatchField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    numeric: Boolean = false,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, color = TextSecondary) },
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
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
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
    )
}

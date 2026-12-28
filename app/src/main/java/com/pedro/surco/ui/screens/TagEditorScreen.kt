package com.pedro.surco.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.TagEdit
import com.pedro.surco.data.Track
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.SurcoTopBar
import com.pedro.surco.ui.components.rememberArt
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

@Composable
fun TagEditorScreen(
    track: Track,
    onSave: (TagEdit, ByteArray?, Boolean, (Boolean, String?) -> Unit) -> Unit,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist.takeUnless { it == "Artista desconocido" }.orEmpty()) }
    var album by remember(track.id) { mutableStateOf(track.album.takeUnless { it == "Sin álbum" }.orEmpty()) }
    var albumArtist by remember(track.id) { mutableStateOf(track.albumArtist) }
    var genre by remember(track.id) { mutableStateOf(track.genre.orEmpty()) }
    var composer by remember(track.id) { mutableStateOf(track.composer.orEmpty()) }
    var year by remember(track.id) { mutableStateOf(track.year?.toString().orEmpty()) }
    var trackNumber by remember(track.id) { mutableStateOf(track.trackNumber?.toString().orEmpty()) }
    var discNumber by remember(track.id) { mutableStateOf(track.discNumber?.toString().orEmpty()) }
    var comment by remember(track.id) { mutableStateOf(track.comment.orEmpty()) }
    var lyrics by remember(track.id) { mutableStateOf(track.embeddedLyrics.orEmpty()) }

    var coverBytes by remember(track.id) { mutableStateOf<ByteArray?>(null) }
    var coverRemoved by remember(track.id) { mutableStateOf(false) }
    var coverPreview by remember(track.id) { mutableStateOf<ImageBitmap?>(null) }
    var coverBusy by remember { mutableStateOf(false) }
    val originalArt = rememberArt(track.artPath, 360)
    val hasArtwork = coverPreview != null || (!coverRemoved && originalArt != null)
    var errorText by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        coverBusy = true
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { prepareCoverJpeg(context, uri) }
            coverBusy = false
            if (bytes == null) {
                onMessage("No se pudo leer la imagen elegida")
            } else {
                val bitmap = withContext(Dispatchers.IO) {
                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
                }
                coverBytes = bytes
                coverRemoved = false
                coverPreview = bitmap
            }
        }
    }

    fun submit() {
        if (saving) return
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            errorText = "El título no puede estar vacío."
            return
        }
        errorText = null
        val edit = TagEdit(
            title = cleanTitle,
            artist = artist.trim(),
            album = album.trim(),
            albumArtist = albumArtist.trim(),
            trackNumber = trackNumber.trim().toIntOrNull()?.takeIf { it > 0 },
            discNumber = discNumber.trim().toIntOrNull()?.takeIf { it > 0 },
            year = year.trim().toIntOrNull()?.takeIf { it in 1000..2999 },
            genre = genre.trim(),
            composer = composer.trim(),
            comment = comment.trim(),
            lyrics = lyrics.trim(),
        )
        saving = true
        onSave(edit, coverBytes, coverRemoved) { ok, _ ->
            saving = false
            if (ok) onBack()
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        SurcoTopBar(
            title = "Editar etiquetas",
            subtitle = track.fileName,
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Surface1)
                    .border(1.dp, Outline.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    val preview = coverPreview ?: if (!coverRemoved) originalArt else null
                    if (preview != null) {
                        Image(
                            bitmap = preview,
                            contentDescription = "Portada",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Rounded.Album, contentDescription = null, tint = Copper.copy(alpha = 0.5f), modifier = Modifier.size(36.dp))
                    }
                    if (coverBusy) {
                        Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Copper, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Overline("Portada")
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = when {
                            coverPreview != null -> "Nueva portada lista para guardar"
                            coverRemoved -> "Se quitará la portada al guardar"
                            else -> "Portada incrustada en el FLAC"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallAction(
                            icon = Icons.Rounded.Image,
                            label = if (hasArtwork) "Cambiar" else "Añadir",
                            onClick = { if (!coverBusy) picker.launch("image/*") },
                        )
                        if (hasArtwork) {
                            SmallAction(
                                icon = Icons.Rounded.DeleteOutline,
                                label = "Quitar",
                                tint = Danger,
                                onClick = {
                                    coverBytes = null
                                    coverPreview = null
                                    coverRemoved = true
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Surface1)
                    .border(1.dp, Outline.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Overline("Metadatos")
                EditField("Título", title, { title = it }, required = true)
                EditField("Artista", artist, { artist = it })
                EditField("Álbum", album, { album = it })
                EditField("Artista del álbum", albumArtist, { albumArtist = it })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditField("Año", year, { year = it.filter(Char::isDigit).take(4) }, modifier = Modifier.weight(1f), numeric = true)
                    EditField("Pista", trackNumber, { trackNumber = it.filter(Char::isDigit).take(4) }, modifier = Modifier.weight(1f), numeric = true)
                    EditField("Disco", discNumber, { discNumber = it.filter(Char::isDigit).take(3) }, modifier = Modifier.weight(1f), numeric = true)
                }
                EditField("Género", genre, { genre = it })
                EditField("Compositor", composer, { composer = it })
                EditField("Comentario", comment, { comment = it }, singleLine = false, minLines = 2)
            }

            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Surface1)
                    .border(1.dp, Outline.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                    .padding(16.dp),
            ) {
                Overline("Letras")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Escribe la letra o pega un archivo LRC con marcas de tiempo como [00:12.50] para verla sincronizada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = lyrics,
                    onValueChange = { lyrics = it },
                    placeholder = { Text("Sin letra", color = TextMuted) },
                    minLines = 6,
                    maxLines = 16,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    colors = editFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "Surco reescribe los bloques de etiquetas del FLAC y conserva intacta la corriente de audio original, sin volver a codificar. Los comentarios que no aparecen en este formulario se mantienen tal cual.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            Spacer(Modifier.height(12.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Surface1)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            errorText?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Danger, modifier = Modifier.padding(bottom = 8.dp))
            }
            PillButton(
                text = if (saving) "Guardando…" else "Guardar cambios",
                onClick = { submit() },
                enabled = !saving,
                icon = if (saving) null else Icons.Rounded.CloudUpload,
                modifier = Modifier.fillMaxWidth(),
                height = 50.dp,
            )
        }
    }
}

@Composable
private fun editFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Copper,
    unfocusedBorderColor = Outline,
    cursorColor = Copper,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedContainerColor = Surface2,
    unfocusedContainerColor = Surface2,
    focusedLabelColor = Copper,
    unfocusedLabelColor = TextMuted,
)

@Composable
private fun EditField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    numeric: Boolean = false,
    required: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = {
            Text(
                text = if (required) "$label *" else label,
                style = MaterialTheme.typography.bodySmall,
                color = if (required) CopperBright else TextSecondary,
            )
        },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        textStyle = MaterialTheme.typography.bodyMedium,
        colors = editFieldColors(),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun SmallAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = Copper,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (tint == Danger) Danger.copy(alpha = 0.12f) else Surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = if (tint == Danger) Danger else TextPrimary)
    }
}

private fun prepareCoverJpeg(context: Context, uri: Uri): ByteArray? = runCatching {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1000) sample *= 2
    val decoded = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val maxSide = max(decoded.width, decoded.height)
    val scaled = if (maxSide > 1000) {
        val ratio = 1000f / maxSide
        Bitmap.createScaledBitmap(decoded, (decoded.width * ratio).toInt().coerceAtLeast(1), (decoded.height * ratio).toInt().coerceAtLeast(1), true)
    } else {
        decoded
    }
    val output = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 88, output)
    if (scaled !== decoded) scaled.recycle()
    decoded.recycle()
    output.toByteArray()
}.getOrNull()

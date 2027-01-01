package com.pedro.surco.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.BackupManager
import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.PillStyle
import com.pedro.surco.ui.components.SurcoTopBar
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.Danger
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Sage
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupScreen(
    library: LibraryUiState,
    scrobblePending: Int,
    onExport: (Uri) -> Unit,
    onImport: (Uri, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    var pendingHasCredentials by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) onExport(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val hasCredentials = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { BackupManager.readZip(it) }
                    }.getOrNull()?.let { BackupManager.containsScrobbleCredentials(it) } == true
                }
                pendingHasCredentials = hasCredentials
                pendingImport = uri
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(title = "Copia de seguridad", subtitle = "Exporta o restaura tus datos", onBack = onBack)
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
                    .clip(RoundedCornerShape(20.dp))
                    .background(Surface1)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Overline("Qué incluye la copia")
                Spacer(Modifier.height(10.dp))
                BackupLine("Favoritos", "${library.favorites.size}")
                BackupLine("Listas propias", "${library.playlists.size}")
                BackupLine("Listas inteligentes", "${library.smartPlaylists.size}")
                BackupLine("Colas guardadas", "${library.savedQueues.size}")
                BackupLine("Calificaciones", "${library.ratings.size}")
                BackupLine("Historial de reproducción", "${library.history.size}")
                BackupLine("Ecualizador y perfiles por salida", "Sí")
                BackupLine("ReplayGain, crossfeed y balance", "Sí")
                BackupLine("Ajustes de la app", "Sí")
                BackupLine("Scrobbling (ajustes y cola)", if (scrobblePending > 0) "Sí · $scrobblePending pendientes" else "Sí")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "El archivo es un ZIP con un JSON legible. No se copian los FLAC, las carátulas ni las credenciales de Last.fm o ListenBrainz: solo referencias por nombre de archivo, carpeta, título y artista para volver a enlazar tus pistas al restaurar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            Spacer(Modifier.height(18.dp))
            PillButton(
                text = "Exportar copia de seguridad",
                onClick = {
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                    runCatching { exportLauncher.launch("surco-backup-$stamp.zip") }
                },
                icon = Icons.Rounded.FileUpload,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(18.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Surface1)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Danger, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Al restaurar", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "La copia sustituye tus colecciones actuales (listas, favoritos, listas inteligentes, colas guardadas, calificaciones e historial) por las del archivo. Los ajustes, el ecualizador, los efectos y el scrobbling también se reemplazan. Las pistas se enlazan por carpeta y nombre de archivo; si moviste un archivo, se busca por nombre y, como última opción, por título y artista.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Guarda el ZIP en Descargas, en Drive o donde prefieras. Las credenciales de Last.fm y ListenBrainz no se incluyen; si restauras una copia antigua que las traiga, la app te pedirá confirmación antes de aplicarlas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
            Spacer(Modifier.height(12.dp))
            PillButton(
                text = "Restaurar desde un archivo…",
                onClick = {
                    runCatching { importLauncher.launch(arrayOf("application/zip", "application/json", "application/octet-stream")) }
                },
                icon = Icons.Rounded.FileDownload,
                style = PillStyle.Outline,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Surface2.copy(alpha = 0.6f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "La restauración se hace en segundo plano y no borra ningún archivo de audio. Si la copia no trae credenciales de scrobbling, se conservan las que ya tengas en este dispositivo para el mismo usuario.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    pendingImport?.let { uri ->
        if (pendingHasCredentials) {
            AlertDialog(
                onDismissRequest = { pendingImport = null },
                containerColor = Surface1,
                titleContentColor = TextPrimary,
                textContentColor = TextSecondary,
                shape = RoundedCornerShape(26.dp),
                title = { Text("La copia incluye credenciales", style = MaterialTheme.typography.headlineSmall) },
                text = {
                    Text(
                        "Esta copia antigua guarda claves, sesión o token de scrobbling. Si las restauras, se aplicarán en este dispositivo. La contraseña de Last.fm no se restaura ni se guarda. También puedes importar el resto de la copia sin credenciales.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = {
                            pendingImport = null
                            onImport(uri, false)
                        }) { Text("Sin credenciales", color = TextSecondary) }
                        TextButton(onClick = {
                            pendingImport = null
                            onImport(uri, true)
                        }) { Text("Restaurar todo", color = Copper) }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingImport = null }) { Text("Cancelar", color = TextSecondary) }
                },
            )
        } else {
            AlertDialog(
                onDismissRequest = { pendingImport = null },
                containerColor = Surface1,
                titleContentColor = TextPrimary,
                textContentColor = TextSecondary,
                shape = RoundedCornerShape(26.dp),
                title = { Text("¿Restaurar esta copia?", style = MaterialTheme.typography.headlineSmall) },
                text = {
                    Text(
                        "Se reemplazarán tus listas, favoritos, ajustes, ecualizador y datos de scrobbling por los del archivo. Las credenciales locales se conservan si la copia no trae otras. Esta acción no se puede deshacer.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        pendingImport = null
                        onImport(uri, false)
                    }) { Text("Restaurar", color = Copper) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingImport = null }) { Text("Cancelar", color = TextSecondary) }
                },
            )
        }
    }
}

@Composable
private fun BackupLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = if (value == "Sí") Sage else TextPrimary, fontWeight = FontWeight.SemiBold)
    }
}

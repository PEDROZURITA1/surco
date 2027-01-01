package com.pedro.surco.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.ScrobbleRepository
import com.pedro.surco.data.ScrobbleService
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.PillStyle
import com.pedro.surco.ui.components.SurcoChip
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

@Composable
fun ScrobbleSettingsScreen(
    repository: ScrobbleRepository,
    onBack: () -> Unit,
) {
    val settings by repository.settings.collectAsState()
    val pending by repository.pending.collectAsState()
    val status by repository.status.collectAsState()

    Column(Modifier.fillMaxSize().imePadding()) {
        SurcoTopBar(
            title = "Scrobbling",
            subtitle = "Last.fm y ListenBrainz",
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Surco no envía nada a ningún servidor salvo que actives un servicio aquí. Las reproducciones se guardan primero en una cola local y se envían cuando hay conexión. Una reproducción se registra cuando la pista llega a la mitad de su duración, con un mínimo de 5 segundos y un máximo de 4 minutos (30 segundos si se desconoce la duración).",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(14.dp))
            Overline("Servicio")
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ScrobbleService.entries.forEach { service ->
                    SurcoChip(
                        text = service.label,
                        selected = settings.service == service,
                        onClick = { repository.update { it.copy(service = service) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = when (settings.service) {
                    ScrobbleService.NONE -> "Desactivado: no se registra ni se envía ninguna reproducción."
                    ScrobbleService.LASTFM -> "Last.fm usa su API web oficial con usuario, contraseña y claves de API. La contraseña se usa solo para iniciar sesión y no se guarda en el dispositivo."
                    ScrobbleService.LISTENBRAINZ -> "ListenBrainz usa un token personal. Puedes conseguirlo en listenbrainz.org/settings."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )

            if (settings.service == ScrobbleService.LASTFM) {
                Spacer(Modifier.height(18.dp))
                Overline("Last.fm")
                Spacer(Modifier.height(8.dp))
                ScrobbleField(
                    label = "Usuario",
                    value = settings.lastFmUsername,
                    onChange = { v -> repository.update { it.copy(lastFmUsername = v.trim()) } },
                )
                ScrobbleField(
                    label = "Contraseña",
                    value = settings.lastFmPassword,
                    onChange = { v -> repository.update { it.copy(lastFmPassword = v) } },
                    secret = true,
                )
                ScrobbleField(
                    label = "Clave de API",
                    value = settings.lastFmApiKey,
                    onChange = { v -> repository.update { it.copy(lastFmApiKey = v.trim()) } },
                )
                ScrobbleField(
                    label = "Secreto compartido",
                    value = settings.lastFmApiSecret,
                    onChange = { v -> repository.update { it.copy(lastFmApiSecret = v.trim()) } },
                    secret = true,
                )
                Spacer(Modifier.height(6.dp))
                val canAuth = settings.lastFmUsername.isNotBlank() && settings.lastFmPassword.isNotBlank() &&
                    settings.lastFmApiKey.isNotBlank() && settings.lastFmApiSecret.isNotBlank()
                PillButton(
                    text = if (settings.lastFmSessionKey.isNotBlank()) "Renovar sesión de Last.fm" else "Iniciar sesión en Last.fm",
                    onClick = { repository.authenticateLastFm() },
                    enabled = canAuth,
                    icon = androidx.compose.material.icons.Icons.Rounded.Link,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface1).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (settings.lastFmSessionKey.isNotBlank()) Sage.copy(alpha = 0.18f) else Surface2)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = if (settings.lastFmSessionKey.isNotBlank()) "Sesión activa" else "Sin sesión",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (settings.lastFmSessionKey.isNotBlank()) Sage else TextMuted,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = if (settings.lastFmSessionKey.isNotBlank()) "Clave de sesión guardada en este dispositivo." else "Inicia sesión para obtener la clave de sesión.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    if (settings.lastFmSessionKey.isNotBlank()) {
                        Text(
                            text = "Olvidar",
                            style = MaterialTheme.typography.labelLarge,
                            color = Danger,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { repository.update { it.copy(lastFmSessionKey = "") } }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (settings.service == ScrobbleService.LISTENBRAINZ) {
                Spacer(Modifier.height(18.dp))
                Overline("ListenBrainz")
                Spacer(Modifier.height(8.dp))
                ScrobbleField(
                    label = "Token de usuario",
                    value = settings.listenBrainzToken,
                    onChange = { v -> repository.update { it.copy(listenBrainzToken = v.trim()) } },
                    secret = true,
                )
                Spacer(Modifier.height(6.dp))
                PillButton(
                    text = "Comprobar token",
                    onClick = { repository.validateListenBrainz() },
                    enabled = settings.listenBrainzToken.isNotBlank(),
                    icon = androidx.compose.material.icons.Icons.Rounded.VerifiedUser,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (settings.service != ScrobbleService.NONE) {
                Spacer(Modifier.height(18.dp))
                Overline("Cola de envío")
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Surface1)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = if (pending.isEmpty()) "No hay reproducciones pendientes." else "${pending.size} ${if (pending.size == 1) "reproducción pendiente" else "reproducciones pendientes"} de enviar.",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    if (pending.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        pending.takeLast(4).reversed().forEach { entry ->
                            Text(
                                text = "· ${entry.artist} — ${entry.track}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (settings.ready) "Servicio listo para enviar." else "Faltan credenciales o sesión para enviar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (settings.ready) Sage else TextMuted,
                    )
                }
                Spacer(Modifier.height(10.dp))
                PillButton(
                    text = "Enviar pendientes ahora",
                    onClick = { repository.flush() },
                    enabled = pending.isNotEmpty() && settings.ready,
                    icon = androidx.compose.material.icons.Icons.Rounded.CloudUpload,
                    style = PillStyle.Tonal,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            status?.let { message ->
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Surface2)
                        .clickable { repository.clearStatus() }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text("Último resultado", style = MaterialTheme.typography.labelMedium, color = Copper)
                    Spacer(Modifier.height(3.dp))
                    Text(message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Spacer(Modifier.height(3.dp))
                    Text("Toca para ocultar", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }

            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Surface1)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "Además, en Ajustes › Reproducción puedes activar el broadcast local (desactivado por defecto): Surco envía los avisos clásicos de Android (com.android.music.metachanged, playstatechanged, playbackcomplete y queuechanged) con artista, álbum, pista, duración y posición, para que apps externas como Scrobbledroid o Scrobbler los recojan. Esa opción funciona aunque el servicio de arriba esté desactivado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun ScrobbleField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    secret: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it) },
        label = { Text(label, color = TextSecondary) },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text),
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
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    )
}
